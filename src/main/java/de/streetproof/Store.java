package de.streetproof;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class Store {
    private static final TypeReference<Map<String, Object>> RECORD = new TypeReference<>() {};
    private final Map<String, String> local = new HashMap<>();
    private final ObjectMapper json;
    private final Firestore firestore;

    Store(ObjectMapper json, @Value("${streetproof.store}") String store,
            @Value("${GOOGLE_CLOUD_PROJECT:demo-streetproof}") String project,
            @Value("${STREETPROOF_NAMESPACE:streetproof}") String namespace) {
        this.json = json;
        this.namespace = namespace;
        if (!namespace.matches("[a-z][a-z0-9_-]{0,40}")) throw new IllegalArgumentException("Invalid namespace");
        firestore = switch (store) {
            case "memory" -> null;
            case "firestore" -> FirestoreOptions.newBuilder().setProjectId(project).build().getService();
            default -> throw new IllegalArgumentException("Unknown storage mode");
        };
    }

    // Buffer writer operations so Firestore can perform every transaction read before applying writes.
    private final String namespace;

    <T> T transact(Function<Transaction, T> action) {
        if (firestore == null) {
            synchronized (local) {
                Transaction transaction = new Transaction(local::get);
                T result = action.apply(transaction);
                local.putAll(transaction.writes);
                return result;
            }
        }
        try {
            return firestore.runTransaction(nativeTx -> {
                Transaction transaction = new Transaction(key -> {
                    try {
                        return nativeTx.get(firestore.collection(namespace).document(key)).get().getString("payload");
                    } catch (Exception e) {
                        throw new Unavailable(e);
                    }
                });
                T result = action.apply(transaction);
                transaction.writes.forEach((key, value) ->
                        nativeTx.set(firestore.collection(namespace).document(key), Map.of("payload", value)));
                return result;
            }).get(12, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Unavailable(e);
        } catch (Exception e) {
            for (Throwable cause = e; cause != null; cause = cause.getCause()) {
                if (cause instanceof Api.Fault fault) throw fault;
            }
            throw new Unavailable(e);
        }
    }

    @PreDestroy
    void close() throws Exception {
        if (firestore != null) firestore.close();
    }

    class Transaction {
        private final Function<String, String> read;
        private final Map<String, String> writes = new HashMap<>();
        Transaction(Function<String, String> read) { this.read = read; }

        Map<String, Object> get(String scope, String type, String id) {
            String key = key(scope, type, id);
            String raw = writes.containsKey(key) ? writes.get(key) : read.apply(key);
            try { return raw == null ? Map.of() : json.readValue(raw, RECORD); }
            catch (Exception e) { throw new IllegalStateException("Invalid stored record", e); }
        }

        Map<String, Object> require(String scope, String type, String id) {
            Map<String, Object> record = get(scope, type, id);
            if (record.isEmpty()) throw Api.missing();
            return record;
        }

        void put(String scope, String type, String id, Map<String, Object> value) {
            try {
                String encoded = json.writeValueAsString(value);
                if (encoded.length() > 200_000) throw Api.invalid("recordSize");
                writes.put(key(scope, type, id), encoded);
            } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                throw new IllegalStateException(e);
            }
        }

        List<String> ids(String scope, String type) {
            Object value = get(scope, "index:" + type, "items").get("ids");
            if (!(value instanceof List<?> list)) return List.of();
            return list.stream().map(String.class::cast).toList();
        }

        void index(String scope, String type, String id) {
            List<String> ids = new ArrayList<>(ids(scope, type));
            if (ids.contains(id)) return;
            if (ids.size() >= 500) throw new Api.Fault(409, "collection_limit");
            ids.add(0, id);
            put(scope, "index:" + type, "items", Map.of("ids", ids));
        }

        private String key(String scope, String type, String id) {
            return Api.hash(scope + "\n" + type + "\n" + id);
        }
    }

    static class Unavailable extends RuntimeException {
        Unavailable(Throwable cause) { super(cause); }
    }
}
