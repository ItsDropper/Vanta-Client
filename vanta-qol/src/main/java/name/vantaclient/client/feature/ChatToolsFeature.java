package name.vantaclient.client.feature;

import name.vantaclient.client.config.DropperUtilsConfig;

/**
 * Chat quality of life: merges identical consecutive lines into one line with a counter, keeps more
 * history than vanilla's 100 lines, and records every line so it can be searched (Ctrl+F in chat).
 */
public final class ChatToolsFeature extends Feature {
    public static final ChatToolsFeature INSTANCE = new ChatToolsFeature();

    public static final int MIN_HISTORY = 100;
    public static final int MAX_HISTORY = 1000;

    private ChatToolsFeature() {
        super("Chat Tools",
                "Search chat with Ctrl+F, merge repeated lines and keep a longer chat history.",
                Category.MISC);
    }

    public static boolean collapseDuplicates() {
        return DropperUtilsConfig.get().chatCollapseDuplicates;
    }

    public static void setCollapseDuplicates(boolean value) {
        DropperUtilsConfig.get().chatCollapseDuplicates = value;
        DropperUtilsConfig.save();
    }

    /** Number of chat lines Minecraft keeps; vanilla's 100 when the feature is off. */
    public static int historyLines() {
        if (!INSTANCE.isEnabled()) return MIN_HISTORY;
        return clampHistory(DropperUtilsConfig.get().chatHistoryLines);
    }

    public static int getConfiguredHistoryLines() {
        return clampHistory(DropperUtilsConfig.get().chatHistoryLines);
    }

    public static void setHistoryLines(int value) {
        DropperUtilsConfig.get().chatHistoryLines = clampHistory(value);
        DropperUtilsConfig.save();
    }

    static int clampHistory(int value) {
        return Math.max(MIN_HISTORY, Math.min(MAX_HISTORY, value));
    }

    @Override
    public void saveConfig() {
        DropperUtilsConfig.get().chatTools = isEnabled();
        DropperUtilsConfig.save();
    }

    @Override
    public void loadConfig() {
        setEnabled(DropperUtilsConfig.get().chatTools);
    }
}
