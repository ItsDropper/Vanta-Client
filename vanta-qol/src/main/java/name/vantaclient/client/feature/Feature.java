package name.vantaclient.client.feature;

public abstract class Feature {

    private final String name;
    private final String description;
    private volatile boolean enabled;
    private final Category category;

    public Feature(
            String name,
            String description,
            Category category
    ) {
        this.name = name;
        this.description = description;
        this.category = category;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void toggle() {
        setEnabled(!enabled);
    }

    /**
     * Classpath path of this feature's PNG icon (a square, transparent-cornered image of at least
     * 64 px). The default is {@code /assets/vanta/feature_icons/<name>.png}, where {@code <name>}
     * is the class name without the {@code Feature} suffix, lower case. Override to ship your own.
     * Return null for no icon; the Mods page then draws a neutral tile.
     */
    public String getIconResource() {
        return "/assets/vanta/feature_icons/"
                + getClass().getSimpleName().replaceFirst("Feature$", "").toLowerCase(java.util.Locale.ROOT)
                + ".png";
    }

    public Category getCategory() {
        return category;
    }

    public void saveConfig() {}

    public void loadConfig() {}

    public void setEnabled(boolean enabled) {

        if (this.enabled == enabled) {
            return;
        }

        this.enabled = enabled;

        if (enabled) {
            onEnable();
        } else {
            onDisable();
        }
    }

    public void onEnable() {}

    public void onDisable() {}
}