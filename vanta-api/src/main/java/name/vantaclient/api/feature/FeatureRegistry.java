package name.vantaclient.api.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Thread-safe registry of features keyed by {@code ownerModId:featureId}. Reads return immutable
 * snapshots; every successful change bumps {@link #revision()} and notifies listeners. Duplicate
 * keys are rejected deterministically (the first registration wins) and recorded in
 * {@link #diagnostics()}.
 */
public final class FeatureRegistry {
    private static final int MAX_DIAGNOSTICS = 64;
    private static final Comparator<FeatureDescriptor> ORDER = Comparator
            .comparing(FeatureDescriptor::ownerModId)
            .thenComparing(FeatureDescriptor::category)
            .thenComparing(FeatureDescriptor::name, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(FeatureDescriptor::id);

    private final Object lock = new Object();
    private final Map<String, FeatureDescriptor> features = new LinkedHashMap<>();
    private final List<String> diagnostics = new ArrayList<>();
    private final List<Consumer<FeatureRegistry>> listeners = new CopyOnWriteArrayList<>();
    private final AtomicLong revision = new AtomicLong();
    private volatile List<FeatureDescriptor> snapshot = List.of();

    /** Registers one feature. Throws if the key already exists. */
    public void register(FeatureDescriptor feature) {
        registerAll(feature.ownerModId(), List.of(feature));
    }

    /**
     * Registers several features of one mod atomically: either all are added or none. Every
     * feature must be owned by {@code ownerModId}.
     */
    public void registerAll(String ownerModId, List<FeatureDescriptor> toAdd) {
        synchronized (lock) {
            Map<String, FeatureDescriptor> staged = new LinkedHashMap<>();
            for (FeatureDescriptor feature : toAdd) {
                if (!feature.ownerModId().equals(ownerModId))
                    throw reject("Feature " + feature.key() + " is owned by '" + feature.ownerModId()
                            + "', not by '" + ownerModId + "'");
                if (features.containsKey(feature.key()) || staged.putIfAbsent(feature.key(), feature) != null)
                    throw reject("A feature is already registered: " + feature.key());
            }
            if (staged.isEmpty()) return;
            features.putAll(staged);
            publish();
        }
        notifyListeners();
    }

    /** Removes one feature; returns whether something was removed. */
    public boolean unregister(String ownerModId, String featureId) {
        boolean removed;
        synchronized (lock) {
            removed = features.remove(ownerModId + ":" + featureId) != null;
            if (removed) publish();
        }
        if (removed) notifyListeners();
        return removed;
    }

    /** Removes every feature owned by the mod; returns the number removed. */
    public int unregisterAll(String ownerModId) {
        int count;
        synchronized (lock) {
            int before = features.size();
            features.values().removeIf(feature -> feature.ownerModId().equals(ownerModId));
            count = before - features.size();
            if (count > 0) publish();
        }
        if (count > 0) notifyListeners();
        return count;
    }

    /** Immutable snapshot ordered by owner, category, name, id. */
    public List<FeatureDescriptor> snapshot() { return snapshot; }

    public List<FeatureDescriptor> featuresOf(String ownerModId) {
        return snapshot.stream().filter(f -> f.ownerModId().equals(ownerModId)).toList();
    }

    public FeatureDescriptor find(String ownerModId, String featureId) {
        for (FeatureDescriptor feature : snapshot)
            if (feature.ownerModId().equals(ownerModId) && feature.id().equals(featureId)) return feature;
        return null;
    }

    /** Distinct category labels in alphabetical order. */
    public List<String> categories() {
        TreeSet<String> set = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (FeatureDescriptor feature : snapshot) set.add(feature.category());
        return List.copyOf(set);
    }

    /** Features matching the query (blank matches all), restricted to a category when non-null. */
    public List<FeatureDescriptor> search(String query, String category) {
        return snapshot.stream()
                .filter(f -> category == null || f.category().equalsIgnoreCase(category))
                .filter(f -> f.matches(query))
                .toList();
    }

    /** Monotonic change counter for cheap client-thread polling. */
    public long revision() { return revision.get(); }

    /** Recent rejected registrations, oldest first. */
    public List<String> diagnostics() {
        synchronized (lock) { return List.copyOf(diagnostics); }
    }

    /** Listener runs on the thread that changed the registry, after the snapshot is published. */
    public void addListener(Consumer<FeatureRegistry> listener) { listeners.add(listener); }
    public void removeListener(Consumer<FeatureRegistry> listener) { listeners.remove(listener); }

    private IllegalArgumentException reject(String message) {
        diagnostics.add(message);
        if (diagnostics.size() > MAX_DIAGNOSTICS) diagnostics.remove(0);
        return new IllegalArgumentException(message);
    }

    private void publish() {
        snapshot = features.values().stream().sorted(ORDER).toList();
        revision.incrementAndGet();
    }

    private void notifyListeners() {
        for (Consumer<FeatureRegistry> listener : listeners) {
            try { listener.accept(this); } catch (RuntimeException e) {
                synchronized (lock) { diagnostics.add("Listener failed: " + e); }
            }
        }
    }
}
