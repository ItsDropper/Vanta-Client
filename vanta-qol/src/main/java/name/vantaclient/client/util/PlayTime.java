package name.vantaclient.client.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import name.vantaclient.client.platform.ClientPlatform;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Time spent in worlds and on servers, kept in a small local file and never sent anywhere. Seconds are
 * stored per day and per place; anything older than {@link #KEEP_DAYS} days is dropped.
 */
public final class PlayTime {
    public static final int KEEP_DAYS = 90;
    private static final String WORLD = "world:";
    private static final String SERVER = "server:";
    private static final Gson GSON = new GsonBuilder().create();
    private static final Type TYPE = new TypeToken<TreeMap<String, TreeMap<String, Long>>>() {}.getType();

    /** Where the player spent time: display name plus seconds. */
    public record Place(String name, boolean server, long seconds) {}

    private static PlayTime shared;

    /** ISO date -> place key -> seconds. */
    private final TreeMap<String, TreeMap<String, Long>> days;
    private boolean dirty;

    public PlayTime() {
        this(new TreeMap<>());
    }

    private PlayTime(TreeMap<String, TreeMap<String, Long>> days) {
        this.days = days;
    }

    public static synchronized PlayTime get() {
        if (shared == null) shared = load(file());
        return shared;
    }

    private static Path file() {
        return ClientPlatform.configDirectory().resolve("vanta-play-time.json");
    }

    public static String worldKey(String name) {
        return WORLD + cleanPlace(name);
    }

    public static String serverKey(String name) {
        return SERVER + cleanPlace(name);
    }

    private static String cleanPlace(String name) {
        String value = name == null ? "" : name.strip();
        if (value.isEmpty()) value = "Unnamed";
        return value.length() > 64 ? value.substring(0, 64) : value;
    }

    public synchronized void add(LocalDate day, String placeKey, long seconds) {
        if (seconds <= 0 || placeKey == null || placeKey.isBlank()) return;
        days.computeIfAbsent(day.toString(), key -> new TreeMap<>()).merge(placeKey, seconds, Long::sum);
        dirty = true;
    }

    private long total(Map<String, Long> places) {
        long sum = 0;
        for (long value : places.values()) sum += Math.max(0L, value);
        return sum;
    }

    /** Seconds played on one day. */
    public synchronized long secondsOn(LocalDate day) {
        TreeMap<String, Long> places = days.get(day.toString());
        return places == null ? 0L : total(places);
    }

    /** Seconds for each of the last {@code count} days, oldest first, ending on {@code today}. */
    public synchronized long[] lastDays(LocalDate today, int count) {
        long[] result = new long[count];
        for (int i = 0; i < count; i++) result[i] = secondsOn(today.minusDays(count - 1L - i));
        return result;
    }

    /** Seconds played over the last {@code count} days including today. */
    public synchronized long lastDaysTotal(LocalDate today, int count) {
        long sum = 0;
        for (long value : lastDays(today, count)) sum += value;
        return sum;
    }

    /** Places ranked by time over the last {@code count} days. */
    public synchronized List<Place> topPlaces(LocalDate today, int count, int limit) {
        Map<String, Long> byPlace = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            TreeMap<String, Long> places = days.get(today.minusDays(i).toString());
            if (places != null) places.forEach((key, value) -> byPlace.merge(key, Math.max(0L, value), Long::sum));
        }
        List<Place> result = new ArrayList<>();
        byPlace.forEach((key, value) -> {
            if (value > 0) {
                boolean server = key.startsWith(SERVER);
                result.add(new Place(key.substring(server ? SERVER.length() : key.startsWith(WORLD) ? WORLD.length() : 0), server, value));
            }
        });
        result.sort(Comparator.comparingLong(Place::seconds).reversed());
        return result.size() > limit ? new ArrayList<>(result.subList(0, limit)) : result;
    }

    /** Drops days older than {@link #KEEP_DAYS}. */
    public synchronized void prune(LocalDate today) {
        String oldest = today.minusDays(KEEP_DAYS).toString();
        if (days.headMap(oldest).isEmpty()) return;
        days.headMap(oldest).clear();
        dirty = true;
    }

    /** "3h 20m", "45m" or "under a minute". */
    public static String format(long seconds) {
        if (seconds < 60) return seconds <= 0 ? "0m" : "under a minute";
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        return hours > 0 ? hours + "h " + minutes + "m" : minutes + "m";
    }

    // ------------------------------------------------------------------ storage

    public static PlayTime load(Path path) {
        try {
            if (Files.isRegularFile(path)) {
                TreeMap<String, TreeMap<String, Long>> read = GSON.fromJson(Files.readString(path), TYPE);
                if (read != null) {
                    read.values().removeIf(places -> places == null);
                    return new PlayTime(read);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // A damaged file just starts the history again.
        }
        return new PlayTime();
    }

    public synchronized void save(Path path) {
        if (!dirty) return;
        try {
            Files.createDirectories(path.getParent());
            Path temp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(days, TYPE));
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException ignored) {
            // Stats are a convenience; a read-only config folder must not break the game.
        }
    }

    public void save() {
        save(file());
    }
}
