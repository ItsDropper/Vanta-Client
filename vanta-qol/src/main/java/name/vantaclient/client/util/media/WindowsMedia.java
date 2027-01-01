package name.vantaclient.client.util.media;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

import java.util.ArrayList;
import java.util.List;

/**
 * What is playing on this PC, asked from Windows itself: the same media session service the volume
 * flyout and keyboard media keys use. Apps publish their title, artist and artwork to it, so nothing
 * here records audio, looks at windows or processes, or starts anything.
 *
 * <p>Not thread safe: use one instance from one thread. Interface ids and method slots follow the
 * published Windows metadata (Windows.Media.Control and Windows.Storage.Streams).
 */
public final class WindowsMedia {
    public static final int PLAYING = 4;

    public record Track(String app, String title, String artist, int status) {
        public boolean playing() { return status == PLAYING; }
    }

    private static final String MANAGER_STATICS = "2050c4ee-11a0-57de-aed7-c97c70338245";
    private static final String ASYNC_INFO = "00000036-0000-0000-c000-000000000046";
    private static final String INPUT_STREAM = "905a0fe2-bc53-11df-8c49-001e4fc686da";
    private static final String RANDOM_ACCESS_STREAM = "905a0fe1-bc53-11df-8c49-001e4fc686da";
    private static final String BUFFER_FACTORY = "71af914d-c10f-484b-bc50-14bc623b3a27";
    private static final String BUFFER_BYTES = "905a0fef-bc53-11df-8c49-001e4fc686da";
    private static final int MAX_ARTWORK = 4 * 1024 * 1024;

    private final NativeLibrary combase;
    private Pointer manager;

    public static boolean supported() {
        return Platform.isWindows();
    }

    public WindowsMedia() {
        combase = NativeLibrary.getInstance("combase");
        // 1 = multithreaded apartment. S_FALSE and "already initialised differently" are both usable.
        combase.getFunction("RoInitialize").invokeInt(new Object[] {1});
    }

    /** The session Windows considers current, or null when nothing is publishing one. */
    public Track current() {
        Pointer session = session();
        if (session == null) return null;
        List<Pointer> held = new ArrayList<>(List.of(session));
        try {
            Pointer properties = await(held, call(held, session, 7), 8);
            Pointer playback = call(held, session, 9);
            IntByReference status = new IntByReference();
            check(invoke(playback, 7, status));
            return new Track(string(session, 6), string(properties, 6), string(properties, 9), status.getValue());
        } finally {
            release(held);
        }
    }

    /** The artwork the app published (PNG or JPEG bytes), or null. */
    public byte[] artwork() {
        Pointer session = session();
        if (session == null) return null;
        List<Pointer> held = new ArrayList<>(List.of(session));
        try {
            Pointer properties = await(held, call(held, session, 7), 8);
            PointerByReference reference = new PointerByReference();
            check(invoke(properties, 15, reference));
            if (reference.getValue() == null) return null;
            held.add(reference.getValue());

            Pointer stream = await(held, call(held, reference.getValue(), 6), 8);
            Memory size = new Memory(8);
            check(invoke(query(held, stream, RANDOM_ACCESS_STREAM), 6, size));
            long length = size.getLong(0);
            if (length <= 0 || length > MAX_ARTWORK) return null;

            PointerByReference buffer = new PointerByReference();
            check(invoke(factory(held, "Windows.Storage.Streams.Buffer", BUFFER_FACTORY), 6, (int) length, buffer));
            held.add(buffer.getValue());
            PointerByReference read = new PointerByReference();
            check(invoke(query(held, stream, INPUT_STREAM), 6, buffer.getValue(), (int) length, 0, read));
            held.add(read.getValue());
            // An operation with progress has two extra members before GetResults.
            Pointer filled = await(held, read.getValue(), 10);
            IntByReference count = new IntByReference();
            check(invoke(filled, 7, count));
            PointerByReference bytes = new PointerByReference();
            check(invoke(query(held, filled, BUFFER_BYTES), 3, bytes));
            int usable = Math.min(count.getValue(), (int) length);
            return usable <= 0 ? null : bytes.getValue().getByteArray(0, usable);
        } finally {
            release(held);
        }
    }

    public void playPause() { control(20); }

    public void next() { control(16); }

    public void previous() { control(17); }

    private void control(int slot) {
        Pointer session = session();
        if (session == null) return;
        List<Pointer> held = new ArrayList<>(List.of(session));
        try {
            call(held, session, slot);
        } finally {
            release(held);
        }
    }

    private Pointer session() {
        if (manager == null) {
            List<Pointer> held = new ArrayList<>();
            try {
                Pointer statics = factory(held,
                        "Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager", MANAGER_STATICS);
                Pointer result = await(held, call(held, statics, 6), 8);
                held.remove(result);
                manager = result;
            } finally {
                release(held);
            }
        }
        PointerByReference session = new PointerByReference();
        check(invoke(manager, 6, session));
        return session.getValue();
    }

    // ---- COM plumbing ----

    private static Function method(Pointer object, int slot) {
        Pointer table = object.getPointer(0);
        return Function.getFunction(table.getPointer((long) slot * Native.POINTER_SIZE));
    }

    private static int invoke(Pointer object, int slot, Object... arguments) {
        Object[] all = new Object[arguments.length + 1];
        all[0] = object;
        System.arraycopy(arguments, 0, all, 1, arguments.length);
        return method(object, slot).invokeInt(all);
    }

    /** Calls a method whose only argument is an object out-parameter. */
    private static Pointer call(List<Pointer> held, Pointer object, int slot) {
        PointerByReference out = new PointerByReference();
        check(invoke(object, slot, out));
        Pointer value = out.getValue();
        if (value == null) throw new IllegalStateException("Windows returned nothing");
        held.add(value);
        return value;
    }

    private static Pointer query(List<Pointer> held, Pointer object, String iid) {
        PointerByReference out = new PointerByReference();
        check(invoke(object, 0, guid(iid), out));
        held.add(out.getValue());
        return out.getValue();
    }

    private Pointer factory(List<Pointer> held, String runtimeClass, String iid) {
        PointerByReference name = new PointerByReference();
        check(combase.getFunction("WindowsCreateString").invokeInt(
                new Object[] {new WString(runtimeClass), runtimeClass.length(), name}));
        try {
            PointerByReference out = new PointerByReference();
            check(combase.getFunction("RoGetActivationFactory").invokeInt(
                    new Object[] {name.getValue(), guid(iid), out}));
            held.add(out.getValue());
            return out.getValue();
        } finally {
            combase.getFunction("WindowsDeleteString").invokeInt(new Object[] {name.getValue()});
        }
    }

    /** Waits briefly for a Windows async operation and returns its result. */
    private Pointer await(List<Pointer> held, Pointer operation, int resultSlot) {
        Pointer info = query(held, operation, ASYNC_INFO);
        IntByReference status = new IntByReference();
        long deadline = System.nanoTime() + 2_000_000_000L;
        while (true) {
            check(invoke(info, 7, status));
            if (status.getValue() != 0) break;
            if (System.nanoTime() > deadline) throw new IllegalStateException("Windows media request timed out");
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        if (status.getValue() != 1) throw new IllegalStateException("Windows media request failed");
        return call(held, operation, resultSlot);
    }

    private String string(Pointer object, int slot) {
        PointerByReference value = new PointerByReference();
        check(invoke(object, slot, value));
        Pointer handle = value.getValue();
        if (handle == null) return "";
        try {
            IntByReference length = new IntByReference();
            Pointer chars = (Pointer) combase.getFunction("WindowsGetStringRawBuffer")
                    .invoke(Pointer.class, new Object[] {handle, length});
            return new String(chars.getCharArray(0, length.getValue()));
        } finally {
            combase.getFunction("WindowsDeleteString").invokeInt(new Object[] {handle});
        }
    }

    private static Memory guid(String text) {
        String hex = text.replace("-", "");
        Memory memory = new Memory(16);
        memory.setInt(0, (int) Long.parseLong(hex.substring(0, 8), 16));
        memory.setShort(4, (short) Integer.parseInt(hex.substring(8, 12), 16));
        memory.setShort(6, (short) Integer.parseInt(hex.substring(12, 16), 16));
        for (int i = 0; i < 8; i++) {
            memory.setByte(8 + i, (byte) Integer.parseInt(hex.substring(16 + i * 2, 18 + i * 2), 16));
        }
        return memory;
    }

    private static void check(int result) {
        if (result < 0) throw new IllegalStateException("Windows call failed: 0x" + Integer.toHexString(result));
    }

    private static void release(List<Pointer> held) {
        for (int i = held.size() - 1; i >= 0; i--) {
            if (held.get(i) != null) method(held.get(i), 2).invokeInt(new Object[] {held.get(i)});
        }
    }
}
