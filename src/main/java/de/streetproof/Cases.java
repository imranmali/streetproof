package de.streetproof;

import static de.streetproof.Access.actor;
import static de.streetproof.Api.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class Cases {
    static final String DEMO_TIME = "2026-02-01T10:00:00Z";
    private final Store store;
    private final Investigator investigator;
    private final ObjectMapper json;
    private final boolean memory;
    private final PartnerOutbox outbox;

    Cases(Store store, Investigator investigator, ObjectMapper json, PartnerOutbox outbox,
            @Value("${STREETPROOF_VERIFIED_MEMORY:false}") boolean memory) {
        this.store = store;
        this.investigator = investigator;
        this.json = json;
        this.memory = memory;
        this.outbox = outbox;
    }

    @GetMapping("/api/session")
    Object session(HttpServletRequest request) {
        var user = actor(request);
        return data("district", user.district(), "role", user.role(), "mode", user.demo() ? "demo" : "pilot");
    }

    @PostMapping("/api/reports")
    @ResponseStatus(HttpStatus.CREATED)
    Object create(@RequestBody Map<String, Object> input, @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector", "moderator");
        String description = text(input, "text", 4000);
        Works.validateLocation(input);
        return write(user.scope(), user.subject(), "create-report", key, input,
                tx -> saveReport(tx, user, id(), input, description, null));
    }

    static Map<String, Object> saveReport(Store.Transaction tx, Access.Actor user, String id,
            Map<String, Object> input, String description, String ticketId) {
        Map<String, Object> report = data("id", id, "version", 1, "district", user.district(),
                "text", description, "redactedText", redact(description), "street", value(input, "street").strip(),
                "latitude", input.get("latitude") == null ? null : number(input, "latitude"),
                "longitude", input.get("longitude") == null ? null : number(input, "longitude"),
                "reportedAt", user.demo() ? DEMO_TIME : now(), "status", "reported", "updatedAt", now());
        if (ticketId != null) report.put("ticketId", ticketId);
        tx.put(user.scope(), "report", id, report);
        tx.index(user.scope(), "report", id);
        return report;
    }

    @PostMapping("/api/reports/{id}/clarifications")
    Object clarify(@PathVariable String id, @RequestBody Map<String, Object> input,
            @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = reportActor(request, id);
        user.require("inspector");
        String answer = text(input, "answer", 800);
        return write(user.scope(), user.subject(), "clarify:" + id, key, input, tx -> {
            var report = tx.require(user.scope(), "report", id);
            current(report, input);
            if (!value(report, "status").equals("reported")) throw new Fault(409, "case_already_referred");
            String description = value(report, "text") + "\nClarification: " + answer;
            if (description.length() > 4000) throw invalid("answer");
            report.putAll(data("text", description, "redactedText", redact(description),
                    "version", version(report) + 1, "updatedAt", now()));
            tx.put(user.scope(), "report", id, report);
            audit(tx, user, "case-clarified", id);
            return report;
        });
    }

    @GetMapping("/api/reports")
    Object list(@RequestParam(defaultValue = "") String cursor, @RequestParam(defaultValue = "25") int limit,
            @RequestParam(defaultValue = "") String status, HttpServletRequest request) {
        return inspectionPage(request, "report", status, cursor, limit);
    }

    @GetMapping("/api/reports/{id}")
    Object get(@PathVariable String id, HttpServletRequest req) {
        var user = reportActor(req, id);
        return store.transact(tx -> {
            var report = tx.require(user.scope(), "report", id);
            var active = tx.get(user.scope(), "latest", id);
            var draft = active.isEmpty() ? Map.of() : tx.get(user.scope(), "run", value(active, "runId"));
            return data("report", report, "draft", draft.isEmpty() ? null : draft,
                    "candidates", Works.candidates(records(tx, user), report));
        });
    }

    @GetMapping("/api/reports/{id}/photo")
    ResponseEntity<byte[]> photo(@PathVariable String id, HttpServletRequest request) {
        var user = reportActor(request, id);
        return store.transact(tx -> {
            var report = tx.require(user.scope(), "report", id);
            return PhotoTickets.photo(tx, PhotoTickets.board(user), value(report, "ticketId"));
        });
    }

    @PutMapping("/api/demo/fixture")
    Object fixture(@RequestBody Map<String, Object> input, HttpServletRequest req) {
        var user = actor(req);
        if (!user.demo()) throw missing();
        String condition = text(input, "surface", 20);
        String note = switch (condition) {
            case "final", "reset" -> "final surface installed";
            case "temporary" -> "Temporary surface; final work scheduled Friday.";
            case "missing" -> "";
            default -> throw invalid("surface");
        };
        return store.transact(tx -> {
            var old = tx.get(user.scope(), "fixture", "F-42");
            long version = old.isEmpty() ? 2 : version(old) + 1;
            var record = Works.demo("F-42", version, note);
            tx.put(user.scope(), "fixture", "F-42", record);
            return record;
        });
    }

    @PostMapping("/api/reports/{id}/investigations")
    ResponseEntity<Map<String, Object>> investigate(@PathVariable String id, @RequestBody Map<String, Object> input,
            @RequestHeader("Idempotency-Key") String key, HttpServletRequest req) {
        var user = reportActor(req, id);
        user.require("inspector");
        String runId = id(), operation = "investigate:" + id;
        var reservation = write(user.scope(), user.subject(), operation, key, input, tx -> {
            var report = tx.require(user.scope(), "report", id);
            current(report, input);
            consume(tx, user.scope(), user.subject(), "investigate", 20);
            var work = Works.candidates(records(tx, user), report);
            var run = data("id", runId, "caseId", id, "status", "running", "createdAt", now(),
                    "caseVersion", version(report), "sourceVersion", sourceVersion(tx, user),
                    "candidates", work);
            tx.put(user.scope(), "run", runId, run);
            tx.put(user.scope(), "latest", id, data("runId", runId));
            return data("id", runId);
        });
        String existing = value(reservation, "id");
        if (!runId.equals(existing)) return response(run(user, id, existing));
        var job = store.transact(tx -> {
            var run = tx.require(user.scope(), "run", runId);
            var report = tx.require(user.scope(), "report", id);
            List<String> historicalIds = memory && !user.demo() ? tx.ids(user.scope(), "memory") : List.of();
            var history = historicalIds.stream().map(item -> tx.require(user.scope(), "memory", item))
                    .filter(item -> !value(report, "street").isBlank()
                            && Works.normalized(value(item, "street")).equals(Works.normalized(value(report, "street"))))
                    .limit(3).toList();
            return new Investigation(report, maps(run.get("candidates")), history);
        });
        var result = investigator.run(runId, String.valueOf(req.getAttribute("requestId")), job.report, job.records, job.history);
        return response(store.transact(tx -> {
            var run = tx.require(user.scope(), "run", runId);
            if (!value(run, "status").equals("running")) return run;
            run.putAll(result);
            tx.put(user.scope(), "run", runId, run);
            return run;
        }));
    }

    @GetMapping("/api/reports/{id}/investigations/{runId}")
    Object result(@PathVariable String id, @PathVariable String runId, HttpServletRequest req) {
        return run(reportActor(req, id), id, runId);
    }

    private Map<String, Object> run(Access.Actor user, String id, String runId) {
        return store.transact(tx -> {
            var run = tx.require(user.scope(), "run", runId);
            if (!id.equals(run.get("caseId"))) throw missing();
            if (value(run, "status").equals("running")
                    && Instant.parse(value(run, "createdAt")).plusSeconds(60).isBefore(Instant.now())) {
                run.putAll(data("status", "manual_review", "action", "manual_review", "providerStatus", "degraded",
                        "rationale", "The investigation expired. Start a new investigation to retry."));
                tx.put(user.scope(), "run", runId, run);
            }
            return run;
        });
    }

    private ResponseEntity<Map<String, Object>> response(Map<String, Object> run) {
        return ResponseEntity.status(value(run, "status").equals("running") ? 202 : 200).body(run);
    }

    @PostMapping("/api/reports/{id}/approvals")
    Object approve(@PathVariable String id, @RequestBody Map<String, Object> input,
            @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = reportActor(request, id);
        user.require("inspector");
        String decisionId = text(input, "decisionId", 80);
        if (!(input.get("expectedSourceVersions") instanceof Map<?, ?> expected)) throw invalid("expectedSourceVersions");
        return write(user.scope(), user.subject(), "approve:" + id, key, input, tx -> {
            var draft = tx.require(user.scope(), "run", decisionId);
            if (!id.equals(draft.get("caseId"))) throw missing();
            var receipt = tx.get(user.scope(), "approval", decisionId);
            if (!receipt.isEmpty()) return receipt;
            var report = tx.require(user.scope(), "report", id);
            if (!value(report, "status").equals("reported")
                    || version(report) != number(draft, "caseVersion").longValue()
                    || sourceVersion(tx, user) != number(draft, "sourceVersion").longValue()) throw new Fault(409, "stale_evidence");
            if (!Investigator.actionable(value(draft, "action"))) throw new Fault(409, "action_not_approvable");
            var cites = maps(draft.get("citations"));
            for (var c : cites) {
                Object revision = expected.get(c.get("recordId"));
                if (revision == null || !String.valueOf(revision).equals(String.valueOf(c.get("version")))) {
                    throw new Fault(409, "stale_evidence");
                }
            }
            receipt = data("id", id(), "caseId", id, "decisionId", decisionId,
                    "jobId", draft.get("jobId"), "action", draft.get("action"), "approvedAt", now(), "delivery", outbox.enabled(user) ? "queued" : "local");
            tx.put(user.scope(), "approval", decisionId, receipt);
            tx.put(user.scope(), "queue", decisionId, receipt);
            tx.index(user.scope(), "queue", decisionId);
            outbox.stage(tx, user, receipt);
            audit(tx, user, "approval", decisionId);
            report.putAll(data("status", "referred", "version", version(report) + 1, "updatedAt", now()));
            tx.put(user.scope(), "report", id, report);
            Petitions.onCaseChange(tx, user, id, "referred", null);
            PhotoTickets.updateStatus(tx, user, report, "referred");
            return receipt;
        });
    }

    @GetMapping("/api/queue")
    Object queue(@RequestParam(defaultValue = "") String cursor, @RequestParam(defaultValue = "25") int limit, HttpServletRequest request) {
        return inspectionPage(request, "queue", "", cursor, limit);
    }

    @PostMapping("/api/reports/{id}/outcomes")
    Object outcome(@PathVariable String id, @RequestBody Map<String, Object> input,
            @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = reportActor(request, id);
        user.require("inspector");
        String finding = text(input, "finding", 1000), source = text(input, "evidenceReference", 300);
        String status = text(input, "status", 20);
        if (!Set.of("inspected", "repaired").contains(status)) throw invalid("status");
        return write(user.scope(), user.subject(), "outcome:" + id, key, input, tx -> {
            var report = tx.require(user.scope(), "report", id);
            current(report, input);
            String previous = value(report, "status");
            if (!Set.of("referred", "inspected").contains(previous)) throw new Fault(409, "invalid_transition");
            String outcomeId = id();
            var outcome = data("id", outcomeId, "caseId", id, "finding", finding, "evidenceReference", source,
                    "status", status, "reviewer", user.subject(), "createdAt", now());
            tx.put(user.scope(), "outcome", outcomeId, outcome);
            if ("repaired".equals(status) && Boolean.TRUE.equals(input.get("allowMemory")) && memory && !user.demo()) {
                tx.put(user.scope(), "memory", id, data("street", redact(value(report, "street")), "finding", redact(finding)));
                tx.index(user.scope(), "memory", id);
            }
            report.putAll(data("status", status, "version", version(report) + 1, "updatedAt", now()));
            tx.put(user.scope(), "report", id, report);
            audit(tx, user, "outcome", outcomeId);
            Petitions.onCaseChange(tx, user, id, status, null);
            PhotoTickets.updateStatus(tx, user, report, status);
            return outcome;
        });
    }

    static void consume(Store.Transaction tx, String scope, String subject, String operation, int maximum) {
        long minute = Instant.now().getEpochSecond() / 60;
        String id = hash(subject + "\n" + operation);
        var previous = tx.get(scope, "rate-limit", id);
        long count = !previous.isEmpty() && number(previous, "minute").longValue() == minute
                ? number(previous, "count").longValue() : 0;
        if (count >= maximum) throw new Fault(429, "rate_limit");
        tx.put(scope, "rate-limit", id, data("minute", minute, "count", count + 1));
    }

    static void audit(Store.Transaction tx, Access.Actor user, String action, String resource) {
        tx.put(user.scope(), "audit", id(), data("actor", user.subject(), "action", action,
                "resource", resource, "createdAt", now()));
    }

    List<Map<String, Object>> records(Store.Transaction tx, Access.Actor user) {
        if (user.demo()) {
            var fibre = tx.get(user.scope(), "fixture", "F-42");
            return List.of(Works.demo("W-17", 1, ""), fibre.isEmpty() ? Works.demo("F-42", 1, "final surface installed") : fibre);
        }
        var snapshot = tx.get(user.scope(), "snapshot", "current");
        return snapshot.isEmpty() ? List.of() : maps(tx.require(user.scope(), "import", value(snapshot, "id")).get("records"));
    }

    long sourceVersion(Store.Transaction tx, Access.Actor user) {
        var stamp = user.demo() ? tx.get(user.scope(), "fixture", "F-42") : tx.get(user.scope(), "snapshot", "current");
        return stamp.isEmpty() ? (user.demo() ? 1 : 0) : version(stamp);
    }

    Map<String, Object> write(String scope, String subject, String operation, String key, Map<String, Object> body,
            java.util.function.Function<Store.Transaction, Map<String, Object>> mutation) {
        if (!key.matches("[a-zA-Z0-9._:-]{1,120}")) throw invalid("Idempotency-Key");
        String fingerprint;
        try {
            var normalized = json.writer().with(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
            fingerprint = hash(normalized.writeValueAsString(body));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw invalid("body");
        }
        String id = hash(subject + "\n" + operation + "\n" + key);
        return store.transact(tx -> {
            var current = tx.get(scope, "idempotency", id);
            if (!current.isEmpty()) {
                if (!fingerprint.equals(current.get("hash"))) throw new Fault(409, "idempotency_conflict");
                return maps(List.of(current.get("receipt"))).getFirst();
            }
            var receipt = mutation.apply(tx);
            tx.put(scope, "idempotency", id, data("hash", fingerprint, "receipt", receipt));
            return receipt;
        });
    }

    Object page(String scope, String type, String status, String cursor, int limit) {
        return store.transact(tx -> paginate(tx.ids(scope, type).stream().map(id -> tx.require(scope, type, id))
                .filter(row -> status.isEmpty() || status.equals(row.get("status"))).toList(), scope + type + status, cursor, limit));
    }

    private static Access.Actor reportActor(HttpServletRequest request, String id) {
        var user = actor(request);
        return Boolean.TRUE.equals(request.getAttribute("sharedDemo")) && id.startsWith("photo-")
                ? PhotoTickets.reportOwner(user) : user;
    }

    private Object inspectionPage(HttpServletRequest request, String type, String status, String cursor, int limit) {
        var user = actor(request);
        if (!Boolean.TRUE.equals(request.getAttribute("sharedDemo"))) {
            return page(user.scope(), type, status, cursor, limit);
        }
        String shared = PhotoTickets.reportOwner(user).scope();
        return store.transact(tx -> paginate(java.util.stream.Stream.of(shared, user.scope())
                .flatMap(scope -> tx.ids(scope, type).stream().map(id -> tx.require(scope, type, id)))
                .filter(row -> status.isEmpty() || status.equals(row.get("status"))).toList(),
                user.scope() + type + status, cursor, limit));
    }

    static Map<String, Object> paginate(List<Map<String, Object>> rows, String query, String cursor, int limit) {
        if (limit < 1 || limit > 100) throw invalid("limit");
        int start = 0;
        if (!cursor.isEmpty()) {
            start = -1;
            for (int i = 0; i < rows.size(); i++) {
                if (cursor.equals(hash(query + "\n" + rows.get(i).get("id")))) { start = i + 1; break; }
            }
            if (start < 0) throw new Fault(400, "invalid_cursor");
        }
        int end = Math.min(start + limit, rows.size());
        return data("items", rows.subList(start, end), "nextCursor",
                end < rows.size() ? hash(query + "\n" + rows.get(end - 1).get("id")) : null);
    }

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> maps(Object value) {
        if (!(value instanceof List<?> list) || list.stream().anyMatch(item -> !(item instanceof Map))) throw invalid("items");
        return (List<Map<String, Object>>) value;
    }

    static String redact(String value) {
        return value.replaceAll("(?i)[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}", "[email]")
                .replaceAll("(?<![\\p{L}\\d])\\+?\\d(?:[ ().-]*\\d){8,}(?![\\p{L}\\d])", "[phone]");
    }
    private record Investigation(Map<String, Object> report, List<Map<String, Object>> records, List<Map<String, Object>> history) {}
}
