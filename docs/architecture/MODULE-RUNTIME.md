# Vanta Managed Module Runtime

## Scope

The managed module runtime is a lifecycle API for modules that explicitly cooperate with Vanta. It is not a second Fabric Loader and does not claim to dynamically register arbitrary Fabric JARs.

Ordinary Fabric mods remain loaded by Fabric Loader from the normal mods directory. They are not repackaged, rewritten, or made dependent on Vanta. Fabric entrypoints, Mixins, access wideners, language adapters, nested JAR resolution, and early initialization continue to belong to Fabric Loader.

## Lifecycle contract

A VantaModule declares a stable ID and any required Vanta-module dependencies. ModuleRuntime serializes operations through the Executor supplied by its host. The Minecraft integration must provide an executor that dispatches callbacks onto the client thread.

Activation has two stages:

1. onLoad prepares resources and adds them to ModuleContext.
2. After preparation succeeds, the runtime activates registrations in declaration order and publishes the module as active.

If preparation or activation fails, the runtime closes all prepared registrations in reverse order. A module is not reported as active unless every registration activation succeeds.

Deactivation first invokes onUnload, then closes registrations in reverse order. Successful closes are remembered; if a close fails, the module remains tracked as FAILED and a later unload call retries only resources that did not close successfully. A module cannot be stopped while another tracked module depends on it.

## Resource ownership

Every externally reachable resource must be registered with ModuleContext. Use register(ModuleRegistration) for resources that need a distinct activation step, or own(AutoCloseable) for resources that only need cleanup.

Registration cleanup must be idempotent. Modules must not leave unmanaged threads, global callbacks, static registries, or references behind. Java cannot forcibly terminate arbitrary module code or guarantee that classes become unloadable while references remain reachable.

## Compatibility boundaries

The initial runtime intentionally does not:

- load arbitrary JARs after Fabric startup;
- add mods to Fabric Loader's resolved mod set;
- apply Mixins or access wideners after startup;
- emulate Fabric language adapters or nested-JAR semantics;
- unload classes or reverse structural changes to already-loaded classes.

Those capabilities require separate, independently verified integration work. Unsupported mods should continue to be installed and loaded normally by Fabric, with a restart when necessary.
