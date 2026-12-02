package de.streetproof;

import static de.streetproof.Access.actor;
import static de.streetproof.Api.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

@RestController
class Operations {
    private final Store store;
    private final Cases cases;
    private final ObjectMapper json;
    private final String build;
    private final String revision;

    Operations(Store store, Cases cases, ObjectMapper json, @Value("${STREETPROOF_BUILD:local}") String build,
            @Value("${K_REVISION:local}") String revision) {
        this.store = store;
        this.cases = cases;
        this.json = json;
        this.build = build;
        this.revision = revision;
    }

    @GetMapping("/health/live")
    Object live() { return data("status", "up", "build", build, "revision", revision); }

    @GetMapping("/health/ready")
    Object ready() {
        store.transact(tx -> tx.get("system", "health", "ready"));
        return data("status", "ready", "fixtureVersion", "1");
    }

    @PostMapping("/api/imports")
    Object stage(@RequestBody Map<String, Object> input, @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector");
        String source = text(input, "sourceReference", 300), checksum = text(input, "checksum", 64);
        if (!"EPSG:4326".equals(input.get("crs"))) throw invalid("crs");
        var rows = Cases.maps(input.get("records"));
        if (rows.isEmpty() || rows.size() > 200) throw invalid("records");
        String fingerprint;
        try {
            String canonical = json.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).writeValueAsString(rows);
            fingerprint = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw invalid("records");
        }
        if (!checksum.equalsIgnoreCase(fingerprint)) throw invalid("checksum");
        return cases.write(user.scope(), user.subject(), "stage-import", key, input, tx -> {
            var existing = tx.get(user.scope(), "import-checksum", fingerprint);
            if (!existing.isEmpty()) return summary(tx.require(user.scope(), "import", value(existing, "id")));
            var accepted = new ArrayList<Map<String, Object>>();
            var errors = new ArrayList<Map<String, Object>>();
            var ids = new HashSet<String>();
            for (int i = 0; i < rows.size(); i++) {
                try { accepted.add(normalize(rows.get(i), ids)); }
                catch (Fault error) { errors.add(data("row", i + 1, "field", error.field, "code", error.code)); }
            }
            String id = id();
            var staged = data("id", id, "version", 1, "checksum", fingerprint, "sourceReference", source,
                    "records", accepted, "errors", errors, "status", errors.isEmpty() ? "staged" : "quarantined", "createdAt", now());
            tx.put(user.scope(), "import", id, staged);
            tx.put(user.scope(), "import-checksum", fingerprint, data("id", id));
            return summary(staged);
        });
    }

    @GetMapping("/api/imports/{id}")
    Object staged(@PathVariable String id, HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector");
        return store.transact(tx -> summary(tx.require(user.scope(), "import", id)));
    }

    @PostMapping("/api/imports/{id}/publish")
    Object publish(@PathVariable String id, @RequestBody Map<String, Object> input,
            @RequestHeader("Idempotency-Key") String key, HttpServletRequest request) {
        var user = actor(request);
        user.require("inspector");
        return cases.write(user.scope(), user.subject(), "publish-import:" + id, key, input, tx -> {
            var staged = tx.require(user.scope(), "import", id);
            var active = tx.get(user.scope(), "snapshot", "current");
            long v = active.isEmpty() ? 0 : version(active);
            if (!value(staged, "status").equals("staged") || version(input) != v) throw new Fault(409, "snapshot_not_publishable");
            var snapshot = data("id", id, "version", v + 1, "updatedAt", now());
            tx.put(user.scope(), "snapshot", "current", snapshot);
            staged.put("status", "published");
            tx.put(user.scope(), "import", id, staged);
            Cases.audit(tx, user, "import-publish", id);
            return snapshot;
        });
    }

    private static Map<String, Object> normalize(Map<String, Object> row, HashSet<String> ids) {
        String id = text(row, "id", 80);
        if (ids.contains(id) || id.equals("_index")) throw invalid("id");
        Works.validateLocation(row);
        if (version(row) < 1) throw invalid("version");
        String timestamp = text(row, "recordedAt", 40);
        try { Instant.parse(timestamp); }
        catch (java.time.format.DateTimeParseException invalidTime) { throw invalid("recordedAt"); }
        String street = text(row, "street", 200), permit = text(row, "permit", 1500);
        String note = value(row, "crewNote");
        if (note.length() > 1500) throw invalid("crewNote");
        int start, end;
        try {
            start = number(row, "startNumber").intValueExact();
            end = number(row, "endNumber").intValueExact();
        } catch (ArithmeticException e) { throw invalid("addressRange"); }
        if (start < 1 || end < start || end > 10000) throw invalid("addressRange");
        ids.add(id);
        return data("id", id, "version", version(row), "street", street, "permit", permit, "crewNote", note,
                "side", text(row, "side", 80), "startNumber", start, "endNumber", end, "recordedAt", timestamp,
                "latitude", row.get("latitude") == null ? null : number(row, "latitude"),
                "longitude", row.get("longitude") == null ? null : number(row, "longitude"));
    }

    private static Map<String, Object> summary(Map<String, Object> item) {
        return data("id", item.get("id"), "status", item.get("status"), "version", item.get("version"),
                "checksum", item.get("checksum"), "errors", item.get("errors"),
                "recordCount", ((List<?>) item.get("records")).size(), "createdAt", item.get("createdAt"));
    }
}
