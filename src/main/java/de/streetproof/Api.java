package de.streetproof;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class Api {
    static Map<String, Object> data(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) result.put((String) pairs[i], pairs[i + 1]);
        return result;
    }

    static String id() { return UUID.randomUUID().toString(); }
    static String now() { return Instant.now().toString(); }
    static String value(Map<String, Object> map, String field) {
        return map.get(field) instanceof String text ? text : "";
    }

    static String text(Map<String, Object> map, String field, int max) {
        String value = value(map, field);
        if (value.isBlank() || value.length() > max) throw invalid(field);
        return value.strip();
    }

    static BigDecimal number(Map<String, Object> map, String field) {
        try {
            BigDecimal result = new BigDecimal(String.valueOf(map.get(field)));
            if (result.precision() > 18 || Math.abs((long) result.scale()) > 8) throw invalid(field);
            return result;
        } catch (NumberFormatException e) {
            throw invalid(field);
        }
    }

    static long version(Map<String, Object> map) {
        try { return number(map, "version").longValueExact(); }
        catch (ArithmeticException e) { throw invalid("version"); }
    }

    static void current(Map<String, Object> actual, Map<String, Object> expected) {
        if (version(actual) != version(expected)) throw new Fault(409, "stale_version");
    }

    static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static Fault invalid(String field) { return new Fault(422, "invalid_input", field); }
    static Fault missing() { return new Fault(404, "not_found"); }

    @ExceptionHandler(Fault.class)
    ResponseEntity<Map<String, Object>> fault(Fault fault, HttpServletRequest request) {
        return ResponseEntity.status(fault.status).body(data("code", fault.code, "message", fault.code,
                "fields", fault.field == null ? List.of() : List.of(fault.field),
                "requestId", request.getAttribute("requestId")));
    }

    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.bind.MissingRequestHeaderException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    ResponseEntity<Map<String, Object>> badRequest(Exception ignored, HttpServletRequest request) {
        return fault(new Fault(400, "malformed_request"), request);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, Object>> oversizedPhoto(HttpServletRequest request) {
        return fault(new Fault(413, "photo_too_large", "photo"), request);
    }

    @ExceptionHandler(Store.Unavailable.class)
    ResponseEntity<Map<String, Object>> unavailable(Store.Unavailable ignored, HttpServletRequest request) {
        return fault(new Fault(503, "storage_unavailable"), request);
    }

    static class Fault extends RuntimeException {
        final int status;
        final String code;
        final String field;
        Fault(int status, String code) { this(status, code, null); }
        Fault(int status, String code, String field) {
            super(code);
            this.status = status;
            this.code = code;
            this.field = field;
        }
    }
}
