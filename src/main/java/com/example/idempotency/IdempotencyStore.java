package com.example.idempotency;

import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory idempotency store backed by a {@link ConcurrentHashMap}.
 * Tracks keys in {@link State#IN_PROGRESS} while executing and {@link State#COMPLETED}
 * once the HTTP status and response body can be replayed.
 */
@Component
public class IdempotencyStore {

    public enum State {
        IN_PROGRESS,
        COMPLETED
    }

    public record Entry(State state, HttpStatusCode status, Object body) {

        private static final Entry IN_PROGRESS_ENTRY = new Entry(State.IN_PROGRESS, null, null);

        public static Entry inProgress() {
            return IN_PROGRESS_ENTRY;
        }

        public static Entry completed(HttpStatusCode status, Object body) {
            return new Entry(State.COMPLETED, Objects.requireNonNull(status, "status must not be null"), body);
        }
    }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    /**
     * Atomically claims {@code key} as {@link State#IN_PROGRESS} if absent.
     *
     * @return {@code null} when this caller acquired the key, or the existing {@link Entry}
     *         ({@code IN_PROGRESS} or {@code COMPLETED}) if another request already registered it.
     */
    public Entry acquireOrGet(String key) {
        return entries.putIfAbsent(key, Entry.inProgress());
    }

    /**
     * Marks {@code key} as {@link State#COMPLETED} and saves its HTTP status and response body.
     */
    public void markCompleted(String key, HttpStatusCode status, Object body) {
        entries.compute(key, (k, v) -> Entry.completed(status, body));
    }

    /**
     * Releases {@code key} only if it is still {@link State#IN_PROGRESS} (for example, on failure).
     */
    public void release(String key) {
        entries.remove(key, Entry.inProgress());
    }

    public void clear() {
        entries.clear();
    }
}
