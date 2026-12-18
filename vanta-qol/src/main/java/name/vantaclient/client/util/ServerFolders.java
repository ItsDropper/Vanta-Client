package name.vantaclient.client.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Groups saved servers into player-named folders. Everything here works on the plain maps kept in the
 * preferences, so it can be tested without a game: {@code folders} maps a normalized address to a folder
 * name and {@code order} lists the folder names in the order the player arranged them.
 */
public final class ServerFolders {
    public static final int MAX_NAME = 24;

    /** A folder and the items in it. {@code folder} is empty for servers that are in no folder. */
    public record Group<T>(String folder, List<T> items) {}

    private ServerFolders() {}

    /** Lower-cases an address and drops the default port, so "Play.Example.net:25565" equals "play.example.net". */
    public static String normalize(String address) {
        if (address == null) return "";
        String value = address.strip().toLowerCase(Locale.ROOT);
        while (value.endsWith(".")) value = value.substring(0, value.length() - 1);
        if (value.endsWith(":25565")) value = value.substring(0, value.length() - 6);
        return value;
    }

    /** Trims, collapses inner spaces and cuts a folder name to {@link #MAX_NAME} characters. */
    public static String cleanName(String name) {
        if (name == null) return "";
        String value = name.strip().replaceAll("\\s+", " ");
        if (value.length() > MAX_NAME) value = value.substring(0, MAX_NAME).strip();
        return value;
    }

    private static String existing(List<String> order, String name) {
        for (String candidate : order) if (candidate.equalsIgnoreCase(name)) return candidate;
        return null;
    }

    public static String folderOf(Map<String, String> folders, String address) {
        String folder = folders.get(normalize(address));
        return folder == null ? "" : folder;
    }

    /** Creates a folder if it does not exist and returns its stored spelling, or "" for an unusable name. */
    public static String create(List<String> order, String name) {
        String clean = cleanName(name);
        if (clean.isEmpty()) return "";
        String known = existing(order, clean);
        if (known != null) return known;
        order.add(clean);
        return clean;
    }

    /** Puts a server into a folder (creating it) or, with a blank name, takes it out of any folder. */
    public static void assign(Map<String, String> folders, List<String> order, String address, String folder) {
        String key = normalize(address);
        if (key.isEmpty()) return;
        String name = create(order, folder);
        if (name.isEmpty()) folders.remove(key);
        else folders.put(key, name);
    }

    /** Renames a folder; renaming onto an existing folder merges the two. Returns false if nothing changed. */
    public static boolean rename(Map<String, String> folders, List<String> order, String from, String to) {
        String source = existing(order, cleanName(from));
        String target = cleanName(to);
        if (source == null || target.isEmpty() || source.equals(target)) return false;
        String known = existing(order, target);
        String finalName = known != null && !known.equalsIgnoreCase(source) ? known : target;
        int index = order.indexOf(source);
        if (known != null && !known.equalsIgnoreCase(source)) {
            order.remove(source);
        } else {
            order.set(index, finalName);
        }
        for (Map.Entry<String, String> entry : folders.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(source)) entry.setValue(finalName);
        }
        return true;
    }

    /** Deletes a folder; its servers simply have no folder afterwards. */
    public static boolean delete(Map<String, String> folders, List<String> order, String folder) {
        String source = existing(order, cleanName(folder));
        if (source == null) return false;
        order.remove(source);
        folders.values().removeIf(value -> value.equalsIgnoreCase(source));
        return true;
    }

    /** Moves a folder one place earlier (-1) or later (+1). */
    public static boolean move(List<String> order, String folder, int direction) {
        int index = order.indexOf(folder);
        int target = index + (direction < 0 ? -1 : 1);
        if (index < 0 || target < 0 || target >= order.size()) return false;
        order.set(index, order.get(target));
        order.set(target, folder);
        return true;
    }

    /** Number of servers in a folder. */
    public static int count(Map<String, String> folders, String folder) {
        int count = 0;
        for (String value : folders.values()) if (value.equalsIgnoreCase(folder)) count++;
        return count;
    }

    public static void recordJoin(Map<String, Long> lastJoined, String address, long nowMillis) {
        String key = normalize(address);
        if (!key.isEmpty()) lastJoined.put(key, nowMillis);
    }

    /** Orders items newest-joined first; servers never joined keep their relative order at the end. */
    public static <T> void sortByRecent(List<T> items, Function<T, String> address, Map<String, Long> lastJoined) {
        items.sort(Comparator.comparingLong((T item) -> -lastJoined.getOrDefault(normalize(address.apply(item)), 0L)));
    }

    /**
     * Splits {@code items} into one group per folder, in folder order, with the servers that are in no
     * folder last. The order of items inside each group is preserved. Empty folders produce empty groups so
     * they stay visible.
     */
    public static <T> List<Group<T>> group(List<T> items, Function<T, String> address,
                                           Map<String, String> folders, List<String> order) {
        Map<String, List<T>> byFolder = new LinkedHashMap<>();
        for (String folder : order) byFolder.put(folder, new ArrayList<>());
        List<T> loose = new ArrayList<>();
        for (T item : items) {
            String folder = folderOf(folders, address.apply(item));
            List<T> bucket = folder.isEmpty() ? null : byFolder.get(existing(order, folder));
            if (bucket == null) loose.add(item);
            else bucket.add(item);
        }
        List<Group<T>> result = new ArrayList<>();
        for (Map.Entry<String, List<T>> entry : byFolder.entrySet()) result.add(new Group<>(entry.getKey(), entry.getValue()));
        if (!loose.isEmpty() || result.isEmpty()) result.add(new Group<>("", loose));
        return result;
    }
}
