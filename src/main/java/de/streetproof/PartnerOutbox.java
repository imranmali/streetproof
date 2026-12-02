package de.streetproof;

import static de.streetproof.Access.actor;
import static de.streetproof.Api.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

@RestController
class PartnerOutbox {
    private final Store store;
    private final ObjectMapper json;
    private final URI endpoint;
    private final String token;
    private final String district;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    PartnerOutbox(Store store, ObjectMapper json, @Value("${STREETPROOF_PARTNER_URL:}") String url,
            @Value("${STREETPROOF_PARTNER_TOKEN:}") String token,
            @Value("${STREETPROOF_PARTNER_DISTRICT:}") String district) {
        this.store = store;
        this.json = json;
        this.token = token;
        this.district = district;
        endpoint = url.isBlank() ? null : URI.create(url.replaceAll("/+$", ""));
        if (endpoint != null && (!"https".equals(endpoint.getScheme()) || endpoint.getHost() == null
                || endpoint.getUserInfo() != null || endpoint.getQuery() != null || endpoint.getFragment() != null
                || token.isBlank() || !district.matches("[a-z0-9-]{1,60}"))) throw new IllegalArgumentException("Invalid partner adapter configuration");
    }

    boolean enabled(Access.Actor user) { return !user.demo() && endpoint != null && district.equals(user.district()); }

    void stage(Store.Transaction tx, Access.Actor user, Map<String, Object> receipt) {
        if (!enabled(user)) return;
        String decisionId = value(receipt, "decisionId");
        String reference = hash(user.district() + "\n" + value(receipt, "id"));
        tx.put(user.scope(), "delivery", decisionId, data("id", decisionId, "reference", reference,
                "status", "pending", "attempts", 0, "jobId", receipt.get("jobId"), "action", receipt.get("action")));
    }

    @GetMapping("/api/queue/{id}/delivery")
    Object status(@PathVariable String id, HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector", "reviewer");
        return store.transact(tx -> tx.require(user.scope(), "delivery", id));
    }

    @PostMapping("/api/queue/{id}/deliver")
    Object deliver(@PathVariable String id, HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector");
        if (!enabled(user)) throw missing();
        String lease = id();
        var claim = store.transact(tx -> {
            var delivery = tx.require(user.scope(), "delivery", id);
            String state = value(delivery, "status");
            if (Set.of("accepted", "manual_reconciliation").contains(state)) return delivery;
            Instant now = Instant.now();
            if ((state.equals("sending") && Instant.parse(value(delivery, "leaseExpiry")).isAfter(now))
                    || (state.equals("retry") && Instant.parse(value(delivery, "nextAttempt")).isAfter(now))) {
                throw new Fault(409, "delivery_in_progress");
            }
            int attempts = number(delivery, "attempts").intValueExact();
            if (attempts >= 5) {
                delivery.put("status", "manual_reconciliation");
                tx.put(user.scope(), "delivery", id, delivery);
                return delivery;
            }
            delivery.putAll(data("status", "sending", "lease", lease,
                    "leaseExpiry", now.plusSeconds(45).toString(), "attempts", attempts + 1));
            tx.put(user.scope(), "delivery", id, delivery);
            return delivery;
        });
        String result = lease.equals(claim.get("lease")) ? dispatch(claim) : value(claim, "status");
        return store.transact(tx -> {
            var record = tx.require(user.scope(), "delivery", id);
            if (lease.equals(record.get("lease"))) {
                record.remove("lease");
                record.remove("leaseExpiry");
                record.putAll(data("status", result, "updatedAt", now()));
                if (result.equals("retry")) record.put("nextAttempt", Instant.now()
                        .plusSeconds(5L << number(record, "attempts").intValueExact()).toString());
                tx.put(user.scope(), "delivery", id, record);
                Cases.audit(tx, user, "delivery:" + result, id);
            }
            return record;
        });
    }

    private String dispatch(Map<String, Object> claim) {
        try {
            String reference = value(claim, "reference");
            var lookup = request("/tickets/" + reference).GET().build();
            int found = http.send(lookup, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (found == 200) return "accepted";
            if (found != 404) return retryable(found);
            String body = json.writeValueAsString(data("externalReference", reference,
                    "jobId", claim.get("jobId"), "action", claim.get("action")));
            var create = request("/tickets").header("Idempotency-Key", reference).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            int result = http.send(create, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (result == 200 || result == 201) return "accepted";
            return result == 202 || result == 409 ? "retry" : retryable(result);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return "retry";
        } catch (java.io.IOException transport) {
            return "retry";
        }
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(endpoint + path)).timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + token);
    }

    private static String retryable(int status) {
        return status == 429 || status >= 500 ? "retry" : "manual_reconciliation";
    }
}
