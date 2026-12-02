package de.streetproof;

import static de.streetproof.Access.actor;
import static de.streetproof.Api.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
class Petitions {
    private static final String PUBLIC = "public";
    private final Store store;
    private final Cases cases;

    Petitions(Store store, Cases cases) {
        this.store = store;
        this.cases = cases;
    }

    @GetMapping("/api/petitions")
    Object search(@RequestParam(defaultValue = "") String district,
            @RequestParam(defaultValue = "") String location, @RequestParam(defaultValue = "") String cursor,
            @RequestParam(defaultValue = "25") int limit, HttpServletRequest request) {
        String scope = publicScope(request);
        return store.transact(tx -> Cases.paginate(tx.ids(scope, "published").stream()
                .map(item -> tx.require(scope, "published", item))
                .filter(row -> district.isEmpty() || district.equals(row.get("district")))
                .filter(row -> location.isEmpty() || Works.normalized(value(row, "location")).contains(Works.normalized(location)))
                .toList(), scope + district + "\n" + location, cursor, limit));
    }

    @GetMapping("/api/petitions/{id}")
    Object detail(@PathVariable String id, HttpServletRequest request) {
        return store.transact(tx -> {
            String scope = publicScope(request);
            var view = tx.require(scope, "published", id);
            if (request.getAttribute("actor") instanceof Access.Actor user && user.role().equals("resident")) {
                view.put("supported", Boolean.TRUE.equals(tx.get(scope, "support", supportId(user, id)).get("active")));
            }
            return view;
        });
    }

    @PostMapping("/api/petitions")
    @ResponseStatus(HttpStatus.CREATED)
    Object submit(@RequestBody Map<String, Object> input, @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = actor(request);
        user.require("resident");
        String title = text(input, "title", 120), description = text(input, "description", 2000),
                location = text(input, "location", 200);
        return cases.write(inbox(user), user.subject(), "submit-petition", key, input, tx -> {
            Cases.consume(tx, inbox(user), user.subject(), "petition-submit", 5);
            String id = id();
            var row = data("id", id, "version", 1, "district", user.district(), "title", title,
                    "description", description, "location", location, "status", "pending", "updatedAt", now());
            tx.put(inbox(user), "petition", id, row);
            tx.index(inbox(user), "petition", id);
            tx.index(inbox(user), "owned:" + user.subject(), id);
            return ownView(row);
        });
    }

    @GetMapping("/api/my/petitions")
    Object own(@RequestParam(defaultValue = "") String cursor, @RequestParam(defaultValue = "25") int limit,
            HttpServletRequest request) {
        var user = actor(request);
        user.require("resident");
        return store.transact(tx -> Cases.paginate(tx.ids(inbox(user), "owned:" + user.subject()).stream()
                .map(id -> ownView(tx.require(inbox(user), "petition", id))).toList(),
                inbox(user) + user.subject(), cursor, limit));
    }

    @GetMapping("/api/moderation/petitions")
    Object moderation(@RequestParam(defaultValue = "pending") String status,
            @RequestParam(defaultValue = "") String cursor, @RequestParam(defaultValue = "25") int limit,
            HttpServletRequest request) {
        var user = actor(request);
        user.require("moderator");
        return cases.page(inbox(user), "petition", status, cursor, limit);
    }

    @PostMapping("/api/moderation/petitions/{id}/decision")
    Object moderate(@PathVariable String id, @RequestBody Map<String, Object> input,
            @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = actor(request);
        user.require("moderator");
        String action = text(input, "action", 20), reason = text(input, "reason", 500);
        if (!Set.of("publish", "decline", "redirect", "close").contains(action)) throw invalid("action");
        return cases.write(inbox(user), user.subject(), "moderate:" + id, key, input, tx -> {
            var petition = tx.require(inbox(user), "petition", id);
            current(petition, input);
            String previous = value(petition, "status");
            if ((Set.of("publish", "decline").contains(action) && !previous.equals("pending"))
                    || (action.equals("close") && !previous.equals("published"))
                    || (action.equals("redirect") && !Set.of("pending", "published").contains(previous))) {
                throw new Fault(409, "invalid_transition");
            }
            String pub = publicScope(user);
            var existing = tx.get(pub, "published", id);
            String updated = now();
            if (action.equals("publish")) {
                String caseId = text(input, "caseId", 80);
                var report = tx.require(user.scope(), "report", caseId);
                var view = data("id", id, "district", user.district(), "title", clean(input, "publicTitle", 120),
                        "description", clean(input, "publicDescription", 2000), "location", clean(input, "publicLocation", 120),
                        "status", value(report, "status"), "supportOpen", true, "supportCount", 0,
                        "timeline", List.of(data("status", value(report, "status"), "at", updated)),
                        "updatedAt", updated);
                var estimate = tx.get(user.scope(), "estimate-summary", caseId);
                if (!estimate.isEmpty()) view.put("estimate", estimate);
                tx.put(pub, "published", id, view);
                tx.index(pub, "published", id);
                tx.index(user.scope(), "petitions:" + caseId, id);
            } else if (action.equals("redirect")) {
                String canonical = text(input, "canonicalId", 80);
                var target = tx.require(pub, "published", canonical);
                if (id.equals(canonical) || !user.district().equals(target.get("district"))
                        || !Boolean.TRUE.equals(target.get("supportOpen"))
                        || tx.ids(pub, "redirect-target:" + id).size() > 0) throw invalid("canonicalId");
                tx.index(pub, "redirect-target:" + canonical, id);
                tx.put(pub, "published", id, data("id", id, "district", user.district(), "status", "redirected",
                        "canonicalId", canonical, "updatedAt", updated, "supportOpen", false,
                        "supportCount", existing.getOrDefault("supportCount", 0)));
                tx.index(pub, "published", id);
            } else if (action.equals("close")) {
                existing.putAll(data("status", "closed", "supportOpen", false, "updatedAt", updated));
                tx.put(pub, "published", id, existing);
            }
            petition.putAll(data("status", switch (action) {
                        case "publish" -> "published";
                        case "decline" -> "declined";
                        case "redirect" -> "redirected";
                        default -> "closed";
                    }, "version", version(petition) + 1, "updatedAt", updated));
            tx.put(inbox(user), "petition", id, petition);
            Cases.audit(tx, user, "petition:" + action, id);
            tx.put(user.scope(), "moderation-reason", id, data("reason", reason, "updatedAt", updated));
            return ownView(petition);
        });
    }

    @PutMapping("/api/petitions/{id}/support")
    Object support(@PathVariable String id, HttpServletRequest request) {
        return toggle(actor(request), id, true);
    }

    @DeleteMapping("/api/petitions/{id}/support")
    Object withdraw(@PathVariable String id, HttpServletRequest request) {
        return toggle(actor(request), id, false);
    }

    private Object toggle(Access.Actor user, String id, boolean active) {
        user.require("resident");
        String scope = publicScope(user);
        return store.transact(tx -> {
            var view = tx.require(scope, "published", id);
            String key = supportId(user, id);
            boolean supported = Boolean.TRUE.equals(tx.get(scope, "support", key).get("active"));
            if (active && !Boolean.TRUE.equals(view.get("supportOpen"))) throw new Fault(409, "petition_closed");
            int count = number(view, "supportCount").intValueExact();
            if (active != supported) {
                Cases.consume(tx, scope, user.subject(), "support", 30);
                count += active ? 1 : -1;
                if (count < 0) throw new Fault(409, "support_count_invalid");
                tx.put(scope, "support", key, data("active", active));
                view.put("supportCount", count);
                tx.put(scope, "published", id, view);
            }
            return data("id", id, "supported", active, "supportCount", count);
        });
    }

    static void onCaseChange(Store.Transaction tx, Access.Actor user, String caseId, String status,
            Map<String, Object> estimate) {
        String scope = publicScope(user);
        for (String id : tx.ids(user.scope(), "petitions:" + caseId)) {
            var view = tx.require(scope, "published", id);
            if (Set.of("closed", "redirected").contains(value(view, "status"))) continue;
            String updated = now();
            if (status != null) {
                var history = new ArrayList<>(Cases.maps(view.get("timeline")));
                history.add(data("status", status, "at", updated));
                view.putAll(data("status", status, "timeline", history));
            }
            if (estimate != null) view.put("estimate", estimate);
            view.put("updatedAt", updated);
            tx.put(scope, "published", id, view);
        }
    }

    private static String clean(Map<String, Object> input, String field, int max) {
        return Cases.redact(text(input, field, max));
    }

    private static String inbox(Access.Actor user) { return user.scope() + ":petitions"; }
    private static String publicScope(Access.Actor user) { return user.demo() ? user.scope() + ":public" : PUBLIC; }
    private static String publicScope(HttpServletRequest request) {
        return request.getAttribute("actor") instanceof Access.Actor user ? publicScope(user) : PUBLIC;
    }

    private static String supportId(Access.Actor user, String id) {
        return hash(id + "\n" + user.district() + "\n" + user.subject());
    }

    private static Map<String, Object> ownView(Map<String, Object> row) {
        return data("id", row.get("id"), "version", row.get("version"), "title", row.get("title"),
                "status", row.get("status"), "updatedAt", row.get("updatedAt"));
    }
}
