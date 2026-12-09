package name.vantaclient.api.runtime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Per-activation scope for resources owned by one Vanta module.
 *
 * <p>Modules must put every callback, listener, task handle, or other
 * externally reachable resource they create into this scope. The scope is
 * frozen after VantaModule.onLoad(ModuleContext) returns.</p>
 */
public final class ModuleContext {
    private final String moduleId;
    private final List<ModuleRegistration> registrations = new ArrayList<>();
    private final Set<Integer> closedIndexes = new HashSet<>();
    private boolean frozen;
    private int activatedCount;

    ModuleContext(String moduleId) {
        this.moduleId = Objects.requireNonNull(moduleId, "moduleId");
    }

    public String moduleId() {
        return moduleId;
    }

    /** Adds a prepared registration. It is not visible until activation commits. */
    public synchronized void register(ModuleRegistration registration) {
        if (frozen) {
            throw new IllegalStateException("Module registration scope is already frozen: " + moduleId);
        }
        registrations.add(Objects.requireNonNull(registration, "registration"));
    }

    /** Owns an already-created closeable resource without a separate activation step. */
    public <T extends AutoCloseable> T own(T resource) {
        Objects.requireNonNull(resource, "resource");
        register(() -> resource.close());
        return resource;
    }

    synchronized void activate() throws Exception {
        frozen = true;
        for (ModuleRegistration registration : registrations) {
            registration.activate();
            activatedCount++;
        }
    }

    /**
     * Closes every registration in reverse order. Successful closes are
     * remembered so a cleanup retry never closes them twice.
     */
    synchronized Throwable closeRegistrations() {
        frozen = true;
        Throwable failure = null;
        for (int index = registrations.size() - 1; index >= 0; index--) {
            if (closedIndexes.contains(index)) continue;
            try {
                registrations.get(index).close();
                closedIndexes.add(index);
            } catch (Throwable closeFailure) {
                if (failure == null) failure = closeFailure;
                else failure.addSuppressed(closeFailure);
            }
        }
        return failure;
    }

    synchronized int registrationCount() {
        return registrations.size();
    }

    synchronized int activatedCount() {
        return activatedCount;
    }
}
