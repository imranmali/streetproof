package de.streetproof;

import static de.streetproof.Access.actor;
import static de.streetproof.Api.*;

import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.bind.annotation.*;

@RestController
class Estimates {
    private static final MathContext MATH = MathContext.DECIMAL128;
    private static final String TAX = "exclusive_of_vat";
    private final Store store;
    private final Cases cases;

    Estimates(Store store, Cases cases) { this.store = store; this.cases = cases; }

    @GetMapping("/api/rate-cards")
    Object rates(@RequestParam(defaultValue = "") String cursor, @RequestParam(defaultValue = "25") int limit,
            HttpServletRequest request) {
        var user = actor(request);
        if (user.demo()) return Cases.paginate(List.of(demoRates()), user.scope() + ":rate", cursor, limit);
        return cases.page(user.scope(), "rate", "", cursor, limit);
    }

    @PostMapping("/api/rate-cards")
    Object newRate(@RequestBody Map<String, Object> input, @RequestHeader("Idempotency-Key") String key,
            HttpServletRequest request) {
        var user = actor(request);
        user.require("rate-admin");
        if (user.demo()) throw new Fault(409, "synthetic_rate_card_locked");
        String id = text(input, "id", 80);
        if (!id.matches("[A-Za-z0-9._-]{1,80}") || id.equals("_index")) throw invalid("id");
        var fields = validateRate(input);
        return cases.write(user.scope(), user.subject(), "rate:" + id, key, input, tx -> {
            var old = tx.get(user.scope(), "rate", id);
            long prior = old.isEmpty() ? 0 : version(old);
            if (version(input) != prior) throw new Fault(409, "stale_version");
            var rate = data("id", id, "version", prior + 1, "district", user.district(), "updatedAt", now());
            rate.putAll(fields);
            tx.put(user.scope(), "rate", id, rate);
            tx.index(user.scope(), "rate", id);
            for (String caseId : tx.ids(user.scope(), "estimate-cases:" + id)) markStale(tx, user, caseId);
            Cases.audit(tx, user, "rate", id);
            return rate;
        });
    }

    @GetMapping("/api/reports/{id}/estimates")
    Object history(@PathVariable String id, @RequestParam(defaultValue = "") String cursor,
            @RequestParam(defaultValue = "25") int limit, HttpServletRequest request) {
        var user = actor(request);
        return store.transact(tx -> {
            tx.require(user.scope(), "report", id);
            return Cases.paginate(tx.ids(user.scope(), "estimates:" + id).stream()
                    .map(item -> tx.require(user.scope(), "estimate", item)).toList(), user.scope() + id, cursor, limit);
        });
    }

    @PostMapping("/api/reports/{id}/estimates")
    Object draft(@PathVariable String id, @RequestBody Map<String, Object> input, @RequestHeader("Idempotency-Key") String key,
            HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector");
        String rateId = text(input, "rateCardId", 80);
        String scope = text(input, "scope", 160);
        String repairType = text(input, "repairType", 80);
        BigDecimal quantity = positive(input, "quantity");
        String unit = text(input, "unit", 20);
        if (!Boolean.TRUE.equals(input.get("confirmed"))) throw invalid("confirmed");
        String measurement = text(input, "measurementSource", 300);
        return cases.write(user.scope(), user.subject(), "draft:" + id, key, input, tx -> {
            var report = tx.require(user.scope(), "report", id);
            var rate = rate(tx, user, rateId);
            if (number(input, "rateCardVersion").compareTo(BigDecimal.valueOf(version(rate))) != 0) {
                throw new Fault(409, "stale_rate_card");
            }
            applicable(rate, unit, repairType);
            String draftId = id();
            var active = tx.get(user.scope(), "estimate-active", id);
            long oldScopeVersion = active.isEmpty() ? 0 : number(active, "scopeVersion").longValueExact();
            if (number(input, "expectedScopeVersion").compareTo(BigDecimal.valueOf(oldScopeVersion)) != 0) {
                throw new Fault(409, "stale_scope");
            }
            long scopeVersion = oldScopeVersion + 1;
            var draft = data("id", draftId, "version", 1, "caseId", id, "scopeVersion", scopeVersion,
                    "caseVersion", version(report), "scope", scope, "repairType", repairType, "quantity", quantity,
                    "unit", unit, "measurementSource", measurement, "rateCard", rate, "status", "draft", "createdAt", now(),
                    "low", scenario(rate, quantity, "fastProductivity"), "high", scenario(rate, quantity, "slowProductivity"),
                    "currency", "EUR", "taxBasis", TAX);
            tx.put(user.scope(), "estimate", draftId, draft);
            tx.put(user.scope(), "estimate-active", id, data("id", draftId, "scopeVersion", scopeVersion));
            tx.index(user.scope(), "estimates:" + id, draftId);
            tx.index(user.scope(), "estimate-cases:" + rateId, id);
            markStale(tx, user, id);
            return draft;
        });
    }

    @PostMapping("/api/reports/{id}/estimates/{estimateId}/approval")
    Object approve(@PathVariable String id, @PathVariable String estimateId, @RequestBody Map<String, Object> input,
            @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector");
        if (!(input.get("publish") instanceof Boolean publish)) throw invalid("publish");
        return cases.write(user.scope(), user.subject(), "estimate-approval:" + estimateId, key, input, tx -> {
            var draft = tx.require(user.scope(), "estimate", estimateId);
            if (!id.equals(draft.get("caseId"))) throw missing();
            current(draft, input);
            var active = tx.require(user.scope(), "estimate-active", id);
            var savedRate = map(draft.get("rateCard"));
            var currentRate = rate(tx, user, value(savedRate, "id"));
            if (!estimateId.equals(active.get("id")) || version(savedRate) != version(currentRate)
                    || number(input, "rateCardVersion").compareTo(BigDecimal.valueOf(version(currentRate))) != 0
                    || number(input, "scopeVersion").compareTo(number(draft, "scopeVersion")) != 0
                    || !value(draft, "status").equals("draft")) throw new Fault(409, "stale_estimate");
            applicable(currentRate, value(draft, "unit"), value(draft, "repairType"));
            draft.putAll(data("status", "approved", "version", version(draft) + 1, "approvedAt", now()));
            tx.put(user.scope(), "estimate", estimateId, draft);
            var summary = publish ? data("status", "approved", "scope", Cases.redact(value(draft, "scope")),
                    "taxBasis", TAX, "currency", "EUR", "approvedAt", draft.get("approvedAt"),
                    "low", publicScenario(map(draft.get("low"))), "high", publicScenario(map(draft.get("high"))))
                    : data("status", "withheld");
            tx.put(user.scope(), "estimate-summary", id, summary);
            Cases.audit(tx, user, "estimate-approved", estimateId);
            Petitions.onCaseChange(tx, user, id, null, summary);
            return draft;
        });
    }

    @PostMapping("/api/reports/{id}/actuals")
    Object actual(@PathVariable String id, @RequestBody Map<String, Object> input,
            @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector");
        String ref = text(input, "sourceReference", 150);
        BigDecimal personHours = nonnegative(input, "personHours"), amount = nonnegative(input, "amount");
        String tax = text(input, "taxBasis", 40), currency = text(input, "currency", 3);
        if (!Set.of(TAX, "inclusive_of_vat").contains(tax) || !currency.matches("[A-Z]{3}")) throw invalid("taxBasis");
        String estimateId = text(input, "estimateId", 80);
        long scopeVersion = number(input, "scopeVersion").longValue();
        String actualId = hash(id + "\n" + ref);
        return cases.write(user.scope(), user.subject(), "actual:" + id, key, input, tx -> {
            var report = tx.require(user.scope(), "report", id);
            if (!value(report, "status").equals("repaired")) throw new Fault(409, "repair_not_verified");
            var estimate = tx.require(user.scope(), "estimate", estimateId);
            if (!id.equals(estimate.get("caseId")) || !value(estimate, "status").equals("approved")) throw missing();
            var existing = tx.get(user.scope(), "actual", actualId);
            var actual = data("id", actualId, "caseId", id, "sourceReference", ref, "estimateId", estimateId,
                    "personHours", personHours, "amount", amount, "taxBasis", tax, "currency", currency,
                    "scopeVersion", scopeVersion);
            if (!existing.isEmpty()) {
                for (String field : actual.keySet()) {
                    if (!String.valueOf(actual.get(field)).equals(String.valueOf(existing.get(field)))) {
                        throw new Fault(409, "actual_reference_conflict");
                    }
                }
                return existing;
            }
            boolean comparable = tax.equals(estimate.get("taxBasis")) && currency.equals(estimate.get("currency"))
                    && number(estimate, "scopeVersion").compareTo(BigDecimal.valueOf(scopeVersion)) == 0;
            actual.put("comparable", comparable);
            if (comparable) {
                BigDecimal low = number(map(estimate.get("low")), "total"), high = number(map(estimate.get("high")), "total");
                actual.put("withinEstimate", amount.compareTo(low) >= 0 && amount.compareTo(high) <= 0);
            }
            tx.put(user.scope(), "actual", actualId, actual);
            tx.index(user.scope(), "actuals:" + id, actualId);
            Cases.audit(tx, user, "actual-recorded", actualId);
            return actual;
        });
    }

    @GetMapping("/api/reports/{id}/actuals")
    Object actuals(@PathVariable String id, @RequestParam(defaultValue = "") String cursor,
            @RequestParam(defaultValue = "25") int limit, HttpServletRequest request) {
        var user = actor(request);
        return store.transact(tx -> {
            tx.require(user.scope(), "report", id);
            return Cases.paginate(tx.ids(user.scope(), "actuals:" + id).stream()
                    .map(item -> tx.require(user.scope(), "actual", item)).toList(), user.scope() + ":actuals:" + id, cursor, limit);
        });
    }

    private static void markStale(Store.Transaction tx, Access.Actor user, String caseId) {
        var summary = tx.get(user.scope(), "estimate-summary", caseId);
        if (value(summary, "status").equals("approved")) {
            summary.put("status", "awaiting_review");
            tx.put(user.scope(), "estimate-summary", caseId, summary);
            Petitions.onCaseChange(tx, user, caseId, null, summary);
        }
    }

    private static Map<String, Object> publicScenario(Map<String, Object> full) {
        return data("crewHours", full.get("crewHours"), "personHours", full.get("personHours"), "total", full.get("total"));
    }

    static Map<String, Object> scenario(Map<String, Object> rate, BigDecimal quantity, String productivity) {
        BigDecimal crew = number(rate, "setup").add(quantity.divide(number(rate, productivity), MATH));
        BigDecimal persons = crew.multiply(number(rate, "crewSize"));
        BigDecimal labour = persons.multiply(number(rate, "labour"));
        BigDecimal material = quantity.multiply(number(rate, "material"));
        BigDecimal equipment = crew.multiply(number(rate, "equipment"));
        BigDecimal fees = number(rate, "fees");
        BigDecimal direct = labour.add(material).add(equipment).add(fees);
        BigDecimal contingency = direct.multiply(number(rate, "contingency"));
        return data("crewHours", round(crew), "personHours", round(persons), "labour", round(labour), "material",
                round(material), "equipment", round(equipment), "fees", round(fees),
                "contingency", round(contingency), "total", round(direct.add(contingency)));
    }

    private static BigDecimal round(BigDecimal value) { return value.setScale(2, RoundingMode.HALF_UP); }
    private static BigDecimal nonnegative(Map<String, Object> input, String field) {
        BigDecimal value = number(input, field);
        if (value.signum() < 0) throw invalid(field);
        return value;
    }
    private static BigDecimal positive(Map<String, Object> input, String field) {
        BigDecimal value = number(input, field);
        if (value.signum() <= 0) throw invalid(field);
        return value;
    }

    private static Map<String, Object> validateRate(Map<String, Object> input) {
        var fields = data("unit", text(input, "unit", 20), "repairType", text(input, "repairType", 80),
                "validFrom", date(input, "validFrom").toString(), "validUntil", date(input, "validUntil").toString());
        if (date(input, "validUntil").isBefore(date(input, "validFrom"))) throw invalid("validUntil");
        for (String field : List.of("labour", "material", "equipment", "setup", "fees", "contingency")) {
            fields.put(field, nonnegative(input, field));
        }
        BigDecimal size = positive(input, "crewSize");
        if (size.stripTrailingZeros().scale() > 0 || size.compareTo(BigDecimal.valueOf(100)) > 0) throw invalid("crewSize");
        fields.put("crewSize", size);
        BigDecimal fast = positive(input, "fastProductivity"), slow = positive(input, "slowProductivity");
        if (fast.compareTo(slow) < 0) throw invalid("fastProductivity");
        if (number(fields, "contingency").compareTo(BigDecimal.ONE) > 0) throw invalid("contingency");
        fields.putAll(data("fastProductivity", fast, "slowProductivity", slow, "currency", "EUR", "taxBasis", TAX));
        return fields;
    }

    private static void applicable(Map<String, Object> rate, String unit, String repairType) {
        if (!unit.equals(rate.get("unit")) || !repairType.equals(rate.get("repairType"))) throw invalid("rateCard");
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Europe/Berlin"));
        if (today.isBefore(date(rate, "validFrom")) || today.isAfter(date(rate, "validUntil"))) throw invalid("rateCard");
    }

    private static LocalDate date(Map<String, Object> input, String field) {
        try { return LocalDate.parse(text(input, field, 10)); }
        catch (java.time.format.DateTimeParseException e) { throw invalid(field); }
    }

    private static Map<String, Object> rate(Store.Transaction tx, Access.Actor user, String id) {
        return user.demo() && id.equals("demo-pavement") ? demoRates() : tx.require(user.scope(), "rate", id);
    }

    static Map<String, Object> demoRates() {
        return data("id", "demo-pavement", "version", 1, "unit", "m²", "repairType", "pavement",
                "setup", 1, "crewSize", 2, "labour", 40, "material", 25, "equipment", 20, "fees", 50,
                "fastProductivity", 4, "slowProductivity", 2, "contingency", BigDecimal.valueOf(0.10),
                "validFrom", "2020-01-01", "validUntil", "2099-12-31", "currency", "EUR", "taxBasis", TAX);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object obj) { return (Map<String, Object>) obj; }
}
