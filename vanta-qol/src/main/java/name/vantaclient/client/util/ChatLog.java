package name.vantaclient.client.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * In-memory record of the chat lines received this session. Search and copy operate on this log, so
 * they keep working for lines vanilla has already scrolled out of its own (much shorter) history.
 */
public final class ChatLog {
    /** One received line. {@code repeats} is greater than one when identical consecutive lines were merged. */
    public static final class Entry {
        private final long time;
        private final String text;
        private int repeats = 1;

        Entry(long time, String text) {
            this.time = time;
            this.text = text;
        }

        public long time() { return time; }
        public String text() { return text; }
        public int repeats() { return repeats; }
    }

    public static final int CAPACITY = 2000;

    private static final Object LOCK = new Object();
    private static final List<Entry> ENTRIES = new ArrayList<>();

    private ChatLog() {}

    /**
     * Records a received line and returns how many identical lines in a row have now been seen
     * (1 for a new line, 2 for the first repeat, and so on).
     */
    public static int record(String plainText, long timeMillis) {
        if (plainText == null) return 1;
        String text = plainText.strip();
        if (text.isEmpty()) return 1;
        synchronized (LOCK) {
            Entry last = ENTRIES.isEmpty() ? null : ENTRIES.get(ENTRIES.size() - 1);
            if (last != null && last.text.equals(text)) {
                last.repeats++;
                return last.repeats;
            }
            ENTRIES.add(new Entry(timeMillis, text));
            if (ENTRIES.size() > CAPACITY) ENTRIES.subList(0, ENTRIES.size() - CAPACITY).clear();
            return 1;
        }
    }

    /** Forgets the line the next message would be compared with, e.g. after the chat was cleared. */
    public static void breakRun() {
        synchronized (LOCK) {
            // A sentinel entry cannot be created from player text because record() strips and rejects blanks.
            ENTRIES.add(new Entry(System.currentTimeMillis(), ""));
            if (ENTRIES.size() > CAPACITY) ENTRIES.remove(0);
        }
    }

    public static void clear() {
        synchronized (LOCK) {
            ENTRIES.clear();
        }
    }

    public static int size() {
        synchronized (LOCK) {
            int count = 0;
            for (Entry entry : ENTRIES) if (!entry.text.isEmpty()) count++;
            return count;
        }
    }

    /**
     * Returns the lines matching {@code query}, newest first, at most {@code limit} of them.
     * A query written as {@code /pattern/} is a case-insensitive regular expression; anything else is a
     * case-insensitive substring. A blank query matches every line. An invalid pattern matches nothing.
     */
    public static List<Entry> search(String query, int limit) {
        String needle = query == null ? "" : query.strip();
        Pattern pattern = null;
        if (needle.length() >= 2 && needle.startsWith("/") && needle.endsWith("/")) {
            try {
                pattern = Pattern.compile(needle.substring(1, needle.length() - 1),
                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
            } catch (PatternSyntaxException invalid) {
                return List.of();
            }
        }
        String lowered = needle.toLowerCase(Locale.ROOT);
        List<Entry> result = new ArrayList<>();
        synchronized (LOCK) {
            for (int i = ENTRIES.size() - 1; i >= 0 && result.size() < limit; i--) {
                Entry entry = ENTRIES.get(i);
                if (entry.text.isEmpty()) continue;
                boolean matches = needle.isEmpty()
                        || (pattern != null ? pattern.matcher(entry.text).find()
                        : entry.text.toLowerCase(Locale.ROOT).contains(lowered));
                if (matches) result.add(entry);
            }
        }
        return result;
    }

    /** True when {@code query} is a regular expression that does not compile. */
    public static boolean isInvalidPattern(String query) {
        String needle = query == null ? "" : query.strip();
        if (needle.length() < 2 || !needle.startsWith("/") || !needle.endsWith("/")) return false;
        try {
            Pattern.compile(needle.substring(1, needle.length() - 1));
            return false;
        } catch (PatternSyntaxException invalid) {
            return true;
        }
    }
}
