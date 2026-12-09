package name.vantaclient.api.runtime;

import name.vantaclient.api.ApiRegistry;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Serial, transactional lifecycle manager for cooperative Vanta modules.
 *
 * <p>The supplied executor controls where module callbacks run. A Minecraft
 * integration should provide an executor that dispatches onto the client
 * thread. This runtime deliberately does not load arbitrary Fabric JARs,
 * modify Fabric Loader state, or promise that ordinary Fabric mods can be
 * unloaded.</p>
 */
public final class ModuleRuntime {
    private final Object lock = new Object();
    private final Executor executor;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, ModuleSnapshot> snapshots = new LinkedHashMap<>();

    public ModuleRuntime(Executor executor) {
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    /** Prepares and activates one module after validating its dependencies. */
    public CompletableFuture<ModuleSnapshot> load(VantaModule module) {
        Objects.requireNonNull(module, "module");
        return submit(() -> loadNow(module));
    }

    /**
     * Stops a module after its dependents have stopped. Returns false when no
     * live or cleanup-pending module with that ID exists.
     */
    public CompletableFuture<Boolean> unload(String moduleId) {
        String id = ApiRegistry.requireId(moduleId, "moduleId");
        return submit(() -> unloadNow(id));
    }

    /** Immutable, deterministic snapshot of current and most recent states. */
    public CompletableFuture<List<ModuleSnapshot>> snapshot() {
        return submit(() -> {
            synchronized (lock) {
                return snapshots.values().stream()
                        .sorted(Comparator.comparing(ModuleSnapshot::id))
                        .toList();
            }
        });
    }

    private ModuleSnapshot loadNow(VantaModule module) {
        String id = ApiRegistry.requireId(module.id(), "moduleId");
        Set<String> dependencies = validateDependencies(id, module.dependencies());

        synchronized (lock) {
            if (entries.containsKey(id)) {
                throw new IllegalStateException("Module is already active or awaiting cleanup: " + id);
            }
            for (String dependency : dependencies) {
                Entry required = entries.get(dependency);
                if (required == null || required.state != ModuleSnapshot.State.ACTIVE) {
                    throw new IllegalStateException("Required Vanta module is not active: " + dependency);
                }
            }

            ModuleContext context = new ModuleContext(id);
            Entry entry = new Entry(id, module, context, dependencies);
            entries.put(id, entry);
            publish(entry, ModuleSnapshot.State.PREPARING, "");

            try {
                module.onLoad(context);
                context.activate();
                entry.wasActivated = true;
                publish(entry, ModuleSnapshot.State.ACTIVE, "");
                return snapshots.get(id);
            } catch (Throwable failure) {
                Throwable cleanupFailure = context.closeRegistrations();
                if (cleanupFailure == null) {
                    entries.remove(id);
                } else {
                    entry.state = ModuleSnapshot.State.FAILED;
                }
                String message = describe(failure);
                if (cleanupFailure != null) {
                    if (failure != cleanupFailure) failure.addSuppressed(cleanupFailure);
                    message += "; rollback incomplete: " + describe(cleanupFailure);
                }
                publish(entry, ModuleSnapshot.State.FAILED, message);
                throw new ModuleLifecycleException("Could not activate module '" + id + "'", failure);
            }
        }
    }

    private boolean unloadNow(String id) {
        synchronized (lock) {
            Entry entry = entries.get(id);
            if (entry == null) return false;

            for (Entry candidate : entries.values()) {
                if (candidate != entry && candidate.state != ModuleSnapshot.State.INACTIVE
                        && candidate.dependencies.contains(id)) {
                    throw new IllegalStateException("Cannot stop '" + id
                            + "' while dependent module '" + candidate.id + "' is still present");
                }
            }

            entry.state = ModuleSnapshot.State.STOPPING;
            publish(entry, ModuleSnapshot.State.STOPPING, "");
            String unloadMessage = "";

            if (!entry.unloadInvoked && entry.wasActivated) {
                entry.unloadInvoked = true;
                try {
                    entry.module.onUnload(entry.context);
                } catch (Throwable failure) {
                    unloadMessage = "Module shutdown callback failed: " + describe(failure);
                }
            }

            Throwable cleanupFailure = entry.context.closeRegistrations();
            if (cleanupFailure != null) {
                entry.state = ModuleSnapshot.State.FAILED;
                String message = "Registration cleanup incomplete: " + describe(cleanupFailure);
                if (!unloadMessage.isBlank()) message = unloadMessage + "; " + message;
                publish(entry, ModuleSnapshot.State.FAILED, message);
                throw new ModuleLifecycleException("Could not fully stop module '" + id + "'", cleanupFailure);
            }

            entries.remove(id);
            publish(entry, ModuleSnapshot.State.INACTIVE, unloadMessage);
            return true;
        }
    }

    private static Set<String> validateDependencies(String moduleId, Set<String> dependencies) {
        Objects.requireNonNull(dependencies, "dependencies");
        java.util.LinkedHashSet<String> validated = new java.util.LinkedHashSet<>();
        for (String dependency : dependencies) {
            String id = ApiRegistry.requireId(dependency, "dependencyId");
            if (id.equals(moduleId)) {
                throw new IllegalArgumentException("A module cannot depend on itself: " + moduleId);
            }
            validated.add(id);
        }
        return Set.copyOf(validated);
    }

    private void publish(Entry entry, ModuleSnapshot.State state, String message) {
        entry.state = state;
        snapshots.put(entry.id, new ModuleSnapshot(entry.id, state,
                entry.dependencies, message, entry.context.registrationCount(),
                entry.context.activatedCount()));
    }

    private <T> CompletableFuture<T> submit(ThrowingSupplier<T> operation) {
        CompletableFuture<T> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    future.complete(operation.get());
                } catch (Throwable failure) {
                    future.completeExceptionally(failure);
                }
            });
        } catch (Throwable failure) {
            future.completeExceptionally(failure);
        }
        return future;
    }

    private static String describe(Throwable failure) {
        String message = failure.getMessage();
        return failure.getClass().getSimpleName()
                + (message == null || message.isBlank() ? "" : ": " + message);
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }

    private static final class Entry {
        private final String id;
        private final VantaModule module;
        private final ModuleContext context;
        private final Set<String> dependencies;
        private ModuleSnapshot.State state = ModuleSnapshot.State.PREPARING;
        private boolean unloadInvoked;
        private boolean wasActivated;

        private Entry(String id, VantaModule module, ModuleContext context, Set<String> dependencies) {
            this.id = id;
            this.module = module;
            this.context = context;
            this.dependencies = dependencies;
        }
    }

    /** Failure raised when a module callback or its resource cleanup fails. */
    public static final class ModuleLifecycleException extends RuntimeException {
        public ModuleLifecycleException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
