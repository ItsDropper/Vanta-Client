package name.vantaclient.api.runtime;

/**
 * A resource or callback contributed by a Vanta module.
 *
 * <p>Implementations should make close() idempotent. The runtime calls
 * activate() only after module preparation succeeds and closes registrations
 * in reverse order during rollback or unload.</p>
 */
public interface ModuleRegistration extends AutoCloseable {
    /** Makes the prepared registration visible to the running client. */
    default void activate() throws Exception {}

    /** Removes the registration and releases references owned by it. */
    @Override
    void close() throws Exception;
}
