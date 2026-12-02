package com.int16stone;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** Every loaded connector per UUID in load order: the first alive one owns the UUID, later ones are shadows (copies). */
public class ConnectorIndex<T> {
    private final Map<UUID, List<T>> byId = new HashMap<>();
    private int shared; // UUIDs with more than one entry
    private boolean passed; // the last shadow pass found some
    private volatile int version; // rises with every add and remove

    public synchronized void add(UUID id, T t) {
        List<T> list = byId.computeIfAbsent(id, k -> new ArrayList<>());
        if (list.contains(t)) return;
        list.add(t);
        version++;
        if (list.size() == 2) shared++;
    }

    public synchronized boolean remove(UUID id, T t) {
        List<T> list = byId.get(id);
        if (list == null || !list.remove(t)) return false;
        version++;
        if (list.size() == 1) shared--;
        if (list.isEmpty()) byId.remove(id);
        return true;
    }

    public synchronized T find(UUID id, Predicate<T> alive) {
        for (T t : byId.getOrDefault(id, List.of())) if (alive.test(t)) return t;
        return null;
    }

    /** Changes whenever an entry is added or removed, so a caller may keep what {@link #find} gave it until then. */
    public int version() {
        return version;
    }

    /** Whether any UUID has more than one entry. While none has, no entry is a shadow. */
    public synchronized boolean anyShared() {
        return shared > 0;
    }

    /**
     * Whether the per-tick shadow pass has work: while a UUID is shared, and once more after the last one stopped
     * being shared, so whatever the pass counts for a former shadow is reset.
     */
    public synchronized boolean shadowPassDue() {
        boolean due = shared > 0 || passed;
        passed = shared > 0;
        return due;
    }

    /** A snapshot of every entry, shadows included. */
    public synchronized List<T> all() {
        List<T> out = new ArrayList<>();
        byId.values().forEach(out::addAll);
        return out;
    }

    /** Every alive entry that is not the first alive one for its UUID. */
    public synchronized List<T> shadows(Predicate<T> alive) {
        List<T> out = new ArrayList<>();
        for (List<T> list : byId.values()) {
            boolean first = true;
            for (T t : list) {
                if (!alive.test(t)) continue;
                if (first) first = false;
                else out.add(t);
            }
        }
        return out;
    }
}
