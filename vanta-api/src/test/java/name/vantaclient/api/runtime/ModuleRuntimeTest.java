package name.vantaclient.api.runtime;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;

class ModuleRuntimeTest {
    private static final Executor DIRECT = Runnable::run;

    @Test
    void activationAndCleanupUseRegistrationOrderAndReverseOrder() {
        ModuleRuntime runtime = new ModuleRuntime(DIRECT);
        List<String> events = new ArrayList<>();
        VantaModule module = module("sample", Set.of(), context -> {
            context.register(registration("first", events));
            context.register(registration("second", events));
        }, context -> events.add("module-stop"));

        assertEquals(ModuleSnapshot.State.ACTIVE, runtime.load(module).join().state());
        assertTrue(runtime.unload("sample").join());
        assertEquals(List.of("activate:first", "activate:second", "module-stop",
                "close:second", "close:first"), events);
        assertEquals(ModuleSnapshot.State.INACTIVE, runtime.snapshot().join().get(0).state());
    }

    @Test
    void failedPreparationRollsBackEveryPreparedRegistration() {
        ModuleRuntime runtime = new ModuleRuntime(DIRECT);
        List<String> events = new ArrayList<>();
        int[] attempts = {0};
        VantaModule module = module("broken", Set.of(), context -> {
            context.register(registration("first", events));
            if (++attempts[0] == 1) throw new IllegalStateException("intentional test failure");
        }, context -> {});

        assertThrows(CompletionException.class, () -> runtime.load(module).join());
        assertEquals(List.of("close:first"), events);
        assertEquals(ModuleSnapshot.State.FAILED, runtime.snapshot().join().get(0).state());
        assertEquals(ModuleSnapshot.State.ACTIVE, runtime.load(module).join().state());
    }

    @Test
    void activationFailureRollsBackInReverseOrder() {
        ModuleRuntime runtime = new ModuleRuntime(DIRECT);
        List<String> events = new ArrayList<>();
        VantaModule module = module("activation-failure", Set.of(), context -> {
            context.register(registration("first", events));
            context.register(new ModuleRegistration() {
                @Override public void activate() {
                    events.add("activate:second");
                    throw new IllegalStateException("activation failed");
                }
                @Override public void close() { events.add("close:second"); }
            });
        }, context -> {});

        assertThrows(CompletionException.class, () -> runtime.load(module).join());
        assertEquals(List.of("activate:first", "activate:second", "close:second", "close:first"), events);
    }

    @Test
    void dependenciesMustBeActiveAndCannotBeStoppedBeforeDependents() {
        ModuleRuntime runtime = new ModuleRuntime(DIRECT);
        VantaModule dependent = module("dependent", Set.of("base"), context -> {}, context -> {});
        assertThrows(CompletionException.class, () -> runtime.load(dependent).join());

        runtime.load(module("base", Set.of(), context -> {}, context -> {})).join();
        runtime.load(dependent).join();
        assertThrows(CompletionException.class, () -> runtime.unload("base").join());
        assertTrue(runtime.unload("dependent").join());
        assertTrue(runtime.unload("base").join());
    }

    @Test
    void failedCloseCanBeRetriedWithoutClosingSuccessfulResourcesTwice() {
        ModuleRuntime runtime = new ModuleRuntime(DIRECT);
        List<String> events = new ArrayList<>();
        int[] attempts = {0};
        VantaModule module = module("retry", Set.of(), context -> {
            context.register(registration("first", events));
            context.register(new ModuleRegistration() {
                @Override public void close() {
                    events.add("close:flaky:" + ++attempts[0]);
                    if (attempts[0] == 1) throw new IllegalStateException("try again");
                }
            });
        }, context -> {});

        runtime.load(module).join();
        assertThrows(CompletionException.class, () -> runtime.unload("retry").join());
        assertEquals(ModuleSnapshot.State.FAILED, runtime.snapshot().join().get(0).state());
        assertTrue(runtime.unload("retry").join());
        assertEquals(List.of("activate:first", "close:flaky:1", "close:first", "close:flaky:2"), events);
    }

    @Test
    void executorControlsWhereCallbacksRun() {
        List<Runnable> queued = new ArrayList<>();
        ModuleRuntime runtime = new ModuleRuntime(queued::add);
        List<String> events = new ArrayList<>();
        var result = runtime.load(module("queued", Set.of(), context ->
                events.add("loaded"), context -> {}));

        assertFalse(result.isDone());
        assertTrue(events.isEmpty());
        queued.remove(0).run();
        assertEquals(ModuleSnapshot.State.ACTIVE, result.join().state());
        assertEquals(List.of("loaded"), events);
    }

    private static VantaModule module(String id, Set<String> dependencies,
            ModuleAction load, ModuleAction unload) {
        return new VantaModule() {
            @Override public String id() { return id; }
            @Override public Set<String> dependencies() { return dependencies; }
            @Override public void onLoad(ModuleContext context) throws Exception { load.run(context); }
            @Override public void onUnload(ModuleContext context) throws Exception { unload.run(context); }
        };
    }

    private static ModuleRegistration registration(String id, List<String> events) {
        return new ModuleRegistration() {
            @Override public void activate() { events.add("activate:" + id); }
            @Override public void close() { events.add("close:" + id); }
        };
    }

    @FunctionalInterface
    private interface ModuleAction {
        void run(ModuleContext context) throws Exception;
    }
}
