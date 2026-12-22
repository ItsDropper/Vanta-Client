package name.vantaclient.client.social;

import name.vantaclient.client.config.VantaClientPreferences;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Knows which players are running Vanta Client so their name can carry the Vanta icon.
 *
 * <p>Minecraft has no way for two clients to find each other through a vanilla server, so this
 * talks to a small presence service (see docs/networking/PRESENCE.md). With no service address
 * configured nothing is sent and only your own name shows the icon.
 */
public final class VantaPresence {
    private static final FontDescription FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("vanta", "tag"));
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final long KNOWN_MILLIS = 120_000L;
    private static final long RETRY_MILLIS = 60_000L;
    private static final long HEARTBEAT_MILLIS = 60_000L;
    private static final int BATCH = 40;

    private static final Map<UUID, Long> USERS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> ASKED = new ConcurrentHashMap<>();
    private static final Set<UUID> PENDING = ConcurrentHashMap.newKeySet();
    private static volatile HttpClient http;
    private static long lastHeartbeat;
    private static volatile boolean lookupInFlight;

    private VantaPresence() {}

    /**
     * The icon followed by a space, ready to put in front of a name.
     *
     * <p>The root carries no style. The icon is its own child with the Vanta font; if the root carried
     * that font, every sibling appended after it (the space and the player's name) would inherit it
     * and render as missing-glyph boxes, since the font only defines the icon character.
     */
    public static MutableComponent prefix() {
        return Component.empty()
                .append(Component.literal("\uE000").withStyle(Style.EMPTY.withFont(FONT)))
                .append(Component.literal(" "));
    }

    public static Component withIcon(Component name) {
        return prefix().append(name);
    }

    /** True when this player should show the Vanta icon. */
    public static boolean shows(UUID id) {
        if (id == null || !VantaClientPreferences.get().showVantaTagIcons) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getUser() != null && id.equals(mc.getUser().getProfileId())) return true;
        if (endpoint() == null) return false;
        long now = System.currentTimeMillis();
        Long until = USERS.get(id);
        if (until != null && until > now) return true;
        Long asked = ASKED.get(id);
        if (asked == null || now - asked > RETRY_MILLIS) PENDING.add(id);
        return false;
    }

    private static String endpoint() {
        String value = VantaClientPreferences.get().presenceEndpoint;
        if (value == null) return null;
        value = value.trim();
        if (!value.startsWith("https://")) return null;
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    /** Called every client tick: batches lookups and keeps your own presence alive. */
    public static void tick(Minecraft mc) {
        String base = endpoint();
        if (base == null || mc.getUser() == null) return;
        long now = System.currentTimeMillis();
        if (mc.level != null && mc.getCurrentServer() != null && VantaClientPreferences.get().shareVantaPresence
                && now - lastHeartbeat > HEARTBEAT_MILLIS) {
            lastHeartbeat = now;
            post(base + "/v1/presence", "{\"uuid\":\"" + mc.getUser().getProfileId() + "\"}", null);
        }
        if (!PENDING.isEmpty() && !lookupInFlight && mc.level != null) {
            List<UUID> batch = new ArrayList<>();
            for (UUID id : PENDING) {
                batch.add(id);
                if (batch.size() >= BATCH) break;
            }
            PENDING.removeAll(batch);
            StringBuilder body = new StringBuilder("{\"uuids\":[");
            for (int i = 0; i < batch.size(); i++) {
                if (i > 0) body.append(',');
                body.append('"').append(batch.get(i)).append('"');
                ASKED.put(batch.get(i), now);
            }
            body.append("]}");
            lookupInFlight = true;
            post(base + "/v1/lookup", body.toString(), response -> {
                long expires = System.currentTimeMillis() + KNOWN_MILLIS;
                Matcher matcher = UUID_PATTERN.matcher(response);
                while (matcher.find()) {
                    try {
                        USERS.put(UUID.fromString(matcher.group()), expires);
                    } catch (IllegalArgumentException ignored) {
                        // not a UUID after all
                    }
                }
            });
        }
        if (USERS.size() > 4096) USERS.entrySet().removeIf(entry -> entry.getValue() < now);
        if (ASKED.size() > 4096) ASKED.clear();
    }

    private static void post(String url, String json, java.util.function.Consumer<String> onBody) {
        try {
            if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
                if (onBody != null) lookupInFlight = false;
                if (error == null && response.statusCode() / 100 == 2 && onBody != null) onBody.accept(response.body());
            });
        } catch (RuntimeException error) {
            if (onBody != null) lookupInFlight = false;
        }
    }
}
