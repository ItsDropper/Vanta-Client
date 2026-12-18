package name.vantaclient.client.gui.menu;

import net.minecraft.client.gui.Font;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Text layout helpers for painted menu components. */
public final class MenuText {
    private MenuText() {}

    /**
     * Splits {@code text} into lines no wider than {@code maxWidth} at word boundaries. A word wider
     * than the line is cut to fit. When more than {@code maxLines} lines are needed, the last line ends
     * with an ellipsis.
     */
    public static List<String> wrap(Font font, String text, int maxWidth, Identifier fontId, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isBlank() || maxLines <= 0) return lines;
        StringBuilder line = new StringBuilder();
        boolean truncated = false;
        for (String word : text.strip().split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (MenuTheme.width(font, candidate, fontId) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (line.length() > 0) {
                if (lines.size() + 1 >= maxLines) {
                    truncated = true;
                    line.append(" ").append(word);
                    break;
                }
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(MenuTheme.width(font, word, fontId) <= maxWidth
                    ? word : MenuTheme.fit(font, word, maxWidth, fontId));
        }
        if (line.length() > 0) {
            String last = line.toString();
            lines.add(truncated || MenuTheme.width(font, last, fontId) > maxWidth
                    ? MenuTheme.fit(font, last + (truncated ? "…" : ""), maxWidth, fontId) : last);
        }
        return lines;
    }
}
