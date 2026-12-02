package de.streetproof;

import static de.streetproof.Access.actor;
import static de.streetproof.Api.*;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Base64;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
class PhotoTickets {
    private static final String PUBLIC = "public-tickets";
    private final Store store;
    private final Cases cases;

    PhotoTickets(Store store, Cases cases) {
        this.store = store;
        this.cases = cases;
    }

    @GetMapping("/api/tickets")
    Object list(@RequestParam(defaultValue = "") String cursor, @RequestParam(defaultValue = "25") int limit,
            HttpServletRequest request) {
        Access.Actor user = (Access.Actor) request.getAttribute("actor");
        String scope = board(user);
        return store.transact(tx -> {
            var page = Cases.paginate(tx.ids(scope, "ticket").stream()
                    .map(id -> tx.require(scope, "ticket", id)).toList(), scope, cursor, limit);
            for (var ticket : Cases.maps(page.get("items"))) {
                ticket.put("voted", user != null && voted(tx, scope, user, value(ticket, "id")));
            }
            return page;
        });
    }

    @PostMapping(path = "/api/tickets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Object submit(@RequestParam(required = false) MultipartFile photo, @RequestParam("text") String description,
            @RequestParam String street, @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = actor(request);
        user.require("resident");
        var input = data("street", street, "text", description);
        String cleanDescription = text(input, "text", 4000);
        Works.validateLocation(input);
        input.put("street", street.strip());
        input.put("text", cleanDescription);
        String image = TicketPhoto.normalize(photo);
        input.put("photoHash", hash(image));
        String scope = board(user);
        return cases.write(scope, user.subject(), "submit-photo-ticket", key, input, tx -> {
            Cases.consume(tx, scope, user.subject(), "submit-photo-ticket", 5);
            String ticketId = id();
            Cases.saveReport(tx, reportOwner(user), "photo-" + id(), input, cleanDescription, ticketId);
            var view = data("id", ticketId, "ticket", "SP-" + ticketId.substring(0, 8).toUpperCase(java.util.Locale.ROOT),
                    "photoUrl", "/api/tickets/" + ticketId + "/photo", "status", "reported", "votes", 0);
            tx.put(scope, "photo", ticketId, data("jpeg", image));
            tx.put(scope, "ticket", ticketId, view);
            tx.index(scope, "ticket", ticketId);
            view.put("voted", false);
            return view;
        });
    }

    @GetMapping("/api/tickets/{id}/photo")
    ResponseEntity<byte[]> image(@PathVariable String id, HttpServletRequest request) {
        return store.transact(tx -> photo(tx, board((Access.Actor) request.getAttribute("actor")), id));
    }

    @PutMapping("/api/tickets/{id}/vote")
    Object vote(@PathVariable String id, HttpServletRequest request) {
        return toggle(actor(request), id, true);
    }

    @DeleteMapping("/api/tickets/{id}/vote")
    Object unvote(@PathVariable String id, HttpServletRequest request) {
        return toggle(actor(request), id, false);
    }

    private Object toggle(Access.Actor user, String id, boolean active) {
        user.require("resident");
        String scope = board(user);
        return store.transact(tx -> {
            var ticket = tx.require(scope, "ticket", id);
            int votes = number(ticket, "votes").intValueExact();
            if (voted(tx, scope, user, id) != active) {
                Cases.consume(tx, scope, user.subject(), "vote-photo-ticket", 30);
                votes += active ? 1 : -1;
                tx.put(scope, "vote", voteId(user, id), data("active", active));
                ticket.put("votes", votes);
                tx.put(scope, "ticket", id, ticket);
            }
            return data("id", id, "votes", votes, "voted", active);
        });
    }

    static ResponseEntity<byte[]> photo(Store.Transaction tx, String scope, String id) {
        if (id.isEmpty()) throw missing();
        var image = tx.require(scope, "photo", id);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                .body(Base64.getDecoder().decode(value(image, "jpeg")));
    }

    static void updateStatus(Store.Transaction tx, Access.Actor user, Map<String, Object> report, String status) {
        String ticketId = value(report, "ticketId");
        if (ticketId.isEmpty()) return;
        String scope = board(user);
        var view = tx.require(scope, "ticket", ticketId);
        view.put("status", status);
        tx.put(scope, "ticket", ticketId, view);
    }

    static String board(Access.Actor user) {
        return user != null && user.demo() ? "demo-tickets:" + user.district() : PUBLIC;
    }

    static Access.Actor reportOwner(Access.Actor user) {
        return user.demo() ? new Access.Actor("demo-photo-cases:" + user.district(),
                user.district(), user.subject(), user.role(), true) : user;
    }

    private static boolean voted(Store.Transaction tx, String scope, Access.Actor user, String ticketId) {
        return Boolean.TRUE.equals(tx.get(scope, "vote", voteId(user, ticketId)).get("active"));
    }

    private static String voteId(Access.Actor user, String ticketId) {
        return hash(ticketId + "\n" + user.district() + "\n" + user.subject());
    }
}
