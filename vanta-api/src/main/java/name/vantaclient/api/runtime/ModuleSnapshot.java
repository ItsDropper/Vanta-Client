package name.vantaclient.api.runtime;

import java.util.Set;

/** Immutable diagnostic view of a module lifecycle state. */
public record ModuleSnapshot(
        String id,
        State state,
        Set<String> dependencies,
        String message,
        int registrationCount,
        int activatedRegistrationCount) {

    public enum State {
        PREPARING,
        ACTIVE,
        STOPPING,
        INACTIVE,
        FAILED
    }

    public ModuleSnapshot {
        dependencies = Set.copyOf(dependencies);
        message = message == null ? "" : message;
    }
}
