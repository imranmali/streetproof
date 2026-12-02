package de.streetproof;

import static de.streetproof.Api.*;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class Works {
    private Works() {}

    static Map<String, Object> demo(String id, long revision, String note) {
        boolean fibre = id.equals("F-42");
        return data("id", id, "version", revision, "street", "Beispielstraße",
                "latitude", 52.52, "longitude", fibre ? 13.40525 : 13.405,
                "side", fibre ? "bakery" : "opposite", "startNumber", 16, "endNumber", 20,
                "permit", fibre ? "bakery-side footpath, 16–20" : "opposite footpath, 16–20",
                "recordedAt", "2026-01-01T00:00:00Z", "crewNote", fibre ? note : "final surface installed");
    }

    static List<Map<String, Object>> candidates(List<Map<String, Object>> records, Map<String, Object> report) {
        String street = normalized(value(report, "street"));
        Instant observed = Instant.parse(value(report, "reportedAt"));
        Instant cutoff = observed.minus(365, ChronoUnit.DAYS);
        return records.stream().filter(record -> {
            Instant recorded = Instant.parse(value(record, "recordedAt"));
            return !recorded.isBefore(cutoff) && !recorded.isAfter(observed)
                    && ((!street.isEmpty() && street.equals(normalized(value(record, "street"))))
                        || distance(record, report) <= 150);
        }).sorted(Comparator.comparingDouble((Map<String, Object> job) -> distance(job, report))
                .thenComparing(job -> value(job, "id"))).limit(5).toList();
    }

    static double distance(Map<String, Object> a, Map<String, Object> b) {
        if (a.get("latitude") == null || b.get("latitude") == null) return Double.POSITIVE_INFINITY;
        double lat = number(a, "latitude").doubleValue(), other = number(b, "latitude").doubleValue();
        double lonDelta = number(a, "longitude").subtract(number(b, "longitude")).doubleValue();
        double hav = Math.pow(Math.sin(Math.toRadians(other - lat) / 2), 2)
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(other))
                * Math.pow(Math.sin(Math.toRadians(lonDelta) / 2), 2);
        return 12_742_000 * Math.asin(Math.sqrt(Math.min(1, hav)));
    }

    static String normalized(String street) {
        return Normalizer.normalize(street.strip().toLowerCase(Locale.GERMAN), Normalizer.Form.NFKC)
                .replace("ß", "ss").replaceAll("\\s+", " ");
    }

    static void validateLocation(Map<String, Object> body) {
        if (body.get("latitude") == null && body.get("longitude") == null) {
            text(body, "street", 200);
            return;
        }
        if (number(body, "latitude").abs().compareTo(BigDecimal.valueOf(90)) > 0) throw invalid("latitude");
        if (number(body, "longitude").abs().compareTo(BigDecimal.valueOf(180)) > 0) throw invalid("longitude");
        if (value(body, "street").length() > 200) throw invalid("street");
    }
}
