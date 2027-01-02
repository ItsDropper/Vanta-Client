package name.vantaclient.client.replay;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Windows' own video encoder (Media Foundation), which runs on the graphics card when it can. Nothing
 * is installed or downloaded: the game already ships the library used to call it.
 */
final class WindowsVideoEncoder implements VideoEncoder {
    private static final int MF_VERSION = 0x00020070;

    private static final String MAJOR_TYPE = "48eba18e-f8c9-4687-bf11-0a74c9f96a8f";
    private static final String SUBTYPE = "f7e34c9a-42e8-4714-b74b-cb29d72c35e5";
    private static final String AVG_BITRATE = "20332624-fb0d-4d9e-bd0d-cbf6786c102e";
    private static final String INTERLACE_MODE = "e2724bb8-e676-4806-b4b2-a8d6efb44ccd";
    private static final String FRAME_SIZE = "1652c33d-d6b2-4012-b834-72030849a37d";
    private static final String FRAME_RATE = "c459a2e8-3d2c-4e44-b132-fee5156c7bb0";
    private static final String PIXEL_ASPECT = "c6376a1e-8d0a-4027-be45-6d9a0ad39bb6";
    private static final String DEFAULT_STRIDE = "644b4e48-1e02-4516-b0eb-c01ca9d49ac6";
    private static final String YUV_MATRIX = "3e23d450-2c75-4d25-a00e-b91670d12327";
    private static final String NOMINAL_RANGE = "c21b8ee5-b956-4071-8daf-325edf5cab11";
    private static final String PROFILE = "ad76a80b-2d5c-4e0b-b375-64e520137036";
    private static final String HARDWARE = "a634a91c-822b-41b9-a494-4de4643612b0";
    private static final String VIDEO = "73646976-0000-0010-8000-00aa00389b71";
    private static final String H264 = "34363248-0000-0010-8000-00aa00389b71";
    private static final String NV12 = "3231564e-0000-0010-8000-00aa00389b71";

    private final Format format;
    private final NativeLibrary platform;
    private final NativeLibrary ole;
    private Pointer writer;
    private long frame;

    static boolean supported() {
        return Platform.isWindows() && Platform.is64Bit();
    }

    /** Must be created, used and finished on the same thread. */
    WindowsVideoEncoder(Path file, Format format) throws IOException {
        this.format = format;
        try {
            ole = NativeLibrary.getInstance("ole32");
            platform = NativeLibrary.getInstance("mfplat");
        } catch (UnsatisfiedLinkError missing) {
            // The "N" editions of Windows come without it.
            throw new IOException("Windows has no Media Foundation", missing);
        }
        int started = ole.getFunction("CoInitializeEx").invokeInt(new Object[] {null, 0});
        if (started < 0) throw new IOException("CoInitializeEx: " + Integer.toHexString(started));
        boolean ready = false;
        try {
            check("MFStartup", platform.getFunction("MFStartup").invokeInt(new Object[] {MF_VERSION, 0}));
            try {
                open(file, true);
            } catch (IOException noHardware) {
                release(writer);
                writer = null;
                open(file, false);
            }
            ready = true;
        } finally {
            if (!ready) shutdown();
        }
    }

    private void open(Path file, boolean hardware) throws IOException {
        PointerByReference out = new PointerByReference();
        check("MFCreateAttributes", platform.getFunction("MFCreateAttributes").invokeInt(new Object[] {out, 1}));
        Pointer attributes = out.getValue();
        Pointer output = null;
        Pointer input = null;
        try {
            set(attributes, HARDWARE, hardware ? 1 : 0);
            PointerByReference made = new PointerByReference();
            check("MFCreateSinkWriterFromURL", NativeLibrary.getInstance("mfreadwrite")
                    .getFunction("MFCreateSinkWriterFromURL").invokeInt(new Object[] {
                            new WString(file.toAbsolutePath().toString()), null, attributes, made}));
            writer = made.getValue();

            output = type(H264);
            set(output, AVG_BITRATE, format.bitrate());
            set(output, PROFILE, 100);
            IntByReference stream = new IntByReference();
            check("AddStream", call(writer, 3, output, stream));

            input = type(NV12);
            set(input, DEFAULT_STRIDE, format.width());
            check("SetInputMediaType", call(writer, 4, stream.getValue(), input, null));
            check("BeginWriting", call(writer, 5));
        } finally {
            release(input);
            release(output);
            release(attributes);
        }
    }

    private Pointer type(String subtype) throws IOException {
        PointerByReference out = new PointerByReference();
        check("MFCreateMediaType", platform.getFunction("MFCreateMediaType").invokeInt(new Object[] {out}));
        Pointer type = out.getValue();
        check("SetGUID", call(type, 24, guid(MAJOR_TYPE), guid(VIDEO)));
        check("SetGUID", call(type, 24, guid(SUBTYPE), guid(subtype)));
        set(type, INTERLACE_MODE, 2);
        set(type, YUV_MATRIX, VideoFrames.highDefinition(format.height()) ? 1 : 2);
        set(type, NOMINAL_RANGE, 2);
        pair(type, FRAME_SIZE, format.width(), format.height());
        pair(type, FRAME_RATE, format.fps(), 1);
        pair(type, PIXEL_ASPECT, 1, 1);
        return type;
    }

    @Override
    public void write(byte[] nv12) throws IOException {
        PointerByReference out = new PointerByReference();
        check("MFCreateMemoryBuffer",
                platform.getFunction("MFCreateMemoryBuffer").invokeInt(new Object[] {nv12.length, out}));
        Pointer buffer = out.getValue();
        Pointer sample = null;
        try {
            PointerByReference data = new PointerByReference();
            check("Lock", call(buffer, 3, data, null, null));
            data.getValue().write(0, nv12, 0, nv12.length);
            check("Unlock", call(buffer, 4));
            check("SetCurrentLength", call(buffer, 6, nv12.length));
            PointerByReference made = new PointerByReference();
            check("MFCreateSample", platform.getFunction("MFCreateSample").invokeInt(new Object[] {made}));
            sample = made.getValue();
            check("AddBuffer", call(sample, 42, buffer));
            // Times are in steps of 100 nanoseconds; taken from the frame number so they never drift.
            long at = frame * 10_000_000L / format.fps();
            long next = (frame + 1) * 10_000_000L / format.fps();
            check("SetSampleTime", call(sample, 36, at));
            check("SetSampleDuration", call(sample, 38, next - at));
            check("WriteSample", call(writer, 6, 0, sample));
            frame++;
        } finally {
            release(sample);
            release(buffer);
        }
    }

    @Override
    public void finish() throws IOException {
        try {
            check("Finalize", call(writer, 11));
        } finally {
            shutdown();
        }
    }

    @Override
    public void abort() {
        shutdown();
    }

    private void shutdown() {
        release(writer);
        writer = null;
        platform.getFunction("MFShutdown").invokeInt(new Object[0]);
        ole.getFunction("CoUninitialize").invokeVoid(new Object[0]);
    }

    private static void set(Pointer attributes, String key, int value) throws IOException {
        check("SetUINT32", call(attributes, 21, guid(key), value));
    }

    private static void pair(Pointer attributes, String key, int high, int low) throws IOException {
        check("SetUINT64", call(attributes, 22, guid(key), (long) high << 32 | low));
    }

    /** Calls one method of a COM object by its place in the object's table. */
    private static int call(Pointer object, int method, Object... arguments) {
        Object[] all = new Object[arguments.length + 1];
        all[0] = object;
        System.arraycopy(arguments, 0, all, 1, arguments.length);
        Pointer table = object.getPointer(0);
        return Function.getFunction(table.getPointer((long) method * 8)).invokeInt(all);
    }

    private static void release(Pointer object) {
        if (object != null) call(object, 2);
    }

    private static Memory guid(String text) {
        UUID id = UUID.fromString(text);
        Memory memory = new Memory(16);
        long high = id.getMostSignificantBits();
        memory.setInt(0, (int) (high >>> 32));
        memory.setShort(4, (short) (high >>> 16));
        memory.setShort(6, (short) high);
        memory.setLong(8, Long.reverseBytes(id.getLeastSignificantBits()));
        return memory;
    }

    private static void check(String what, int result) throws IOException {
        if (result < 0) throw new IOException(what + ": " + Integer.toHexString(result));
    }
}
