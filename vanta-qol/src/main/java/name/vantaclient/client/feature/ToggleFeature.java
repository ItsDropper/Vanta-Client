package name.vantaclient.client.feature;

import name.vantaclient.client.config.DropperUtilsConfig;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** A feature whose on/off state is one flag in the config. */
abstract class ToggleFeature extends Feature {
    private final Predicate<DropperUtilsConfig> read;
    private final BiConsumer<DropperUtilsConfig, Boolean> write;

    ToggleFeature(String name, String description, Category category,
            Predicate<DropperUtilsConfig> read, BiConsumer<DropperUtilsConfig, Boolean> write) {
        super(name, description, category);
        this.read = read;
        this.write = write;
    }

    @Override public void onEnable() { store(true); }

    @Override public void onDisable() { store(false); }

    @Override public void loadConfig() { setEnabled(read.test(DropperUtilsConfig.get())); }

    @Override public void saveConfig() { store(isEnabled()); }

    private void store(boolean value) {
        write.accept(DropperUtilsConfig.get(), value);
        DropperUtilsConfig.save();
    }
}
