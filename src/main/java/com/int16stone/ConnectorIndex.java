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

    public synchronized void add(UUID id, T t) {
        List<T> list = byId.computeIfAbsent(id, k -> new ArrayList<>());
        if (!list.contains(t)) list.add(t);
    }

    public synchronized boolean remove(UUID id, T t) {
        List<T> list = byId.get(id);
        if (list == null || !list.remove(t)) return false;
        if (list.isEmpty()) byId.remove(id);
        return true;
    }

    public synchronized T find(UUID id, Predicate<T> alive) {
        for (T t : byId.getOrDefault(id, List.of())) if (alive.test(t)) return t;
        return null;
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
