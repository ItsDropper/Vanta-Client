package name.vantaclient.client.replay;

import org.jcodec.codecs.h264.H264Encoder;
import org.jcodec.common.Codec;
import org.jcodec.common.MuxerTrack;
import org.jcodec.common.VideoCodecMeta;
import org.jcodec.common.io.NIOUtils;
import org.jcodec.common.io.SeekableByteChannel;
import org.jcodec.common.model.ColorSpace;
import org.jcodec.common.model.Packet;
import org.jcodec.common.model.Picture;
import org.jcodec.common.model.Size;
import org.jcodec.containers.mp4.muxer.MP4Muxer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * The encoder that ships with the client, for computers with neither of the faster ones. The video is
 * cut into short runs that do not depend on each other, so every core encodes one at the same time.
 */
final class JavaVideoEncoder implements VideoEncoder {
    private record Encoded(ByteBuffer data, boolean key) {}

    private final Format format;
    private final SeekableByteChannel channel;
    private final MP4Muxer muxer;
    private final MuxerTrack track;
    private final ExecutorService workers;
    private final int limit;
    private final int run;
    private final Deque<Future<List<Encoded>>> pending = new ArrayDeque<>();
    private List<byte[]> group = new ArrayList<>();
    private int written;

    JavaVideoEncoder(Path file, Format format) throws IOException {
        this.format = format;
        int cores = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
        long picture = (long) format.width() * format.height() * 3;
        // Waiting pictures may take a fifth of the game's memory and no more.
        long pictures = Math.max(8, Runtime.getRuntime().maxMemory() / 5 / picture);
        run = (int) Math.max(4, Math.min(12, pictures / (cores + 1)));
        limit = (int) Math.max(1, Math.min(cores, pictures / run - 1));
        workers = Executors.newFixedThreadPool(limit, task -> {
            Thread thread = new Thread(task, "Vanta Replay encoder");
            thread.setDaemon(true);
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
        channel = NIOUtils.writableChannel(file.toFile());
        muxer = MP4Muxer.createMP4MuxerToChannel(channel);
        track = muxer.addVideoTrack(Codec.H264, VideoCodecMeta.createSimpleVideoCodecMeta(
                new Size(format.width(), format.height()), ColorSpace.YUV420J));
    }

    @Override
    public void write(byte[] nv12) throws IOException {
        group.add(nv12.clone());
        if (group.size() >= run) submit();
        while (pending.size() > limit) collect();
    }

    private void submit() {
        if (group.isEmpty()) return;
        List<byte[]> pictures = group;
        group = new ArrayList<>();
        pending.add(workers.submit(() -> encode(pictures)));
    }

    private List<Encoded> encode(List<byte[]> pictures) {
        H264Encoder encoder = H264Encoder.createH264Encoder();
        encoder.setKeyInterval(pictures.size() + 1);
        ByteBuffer scratch = ByteBuffer.allocate(Math.max(1 << 20, encoder.estimateBufferSize(
                Picture.create(format.width(), format.height(), ColorSpace.YUV420J))));
        List<Encoded> out = new ArrayList<>(pictures.size());
        int luma = format.width() * format.height();
        for (int p = 0; p < pictures.size(); p++) {
            byte[] nv12 = pictures.set(p, null);
            Picture picture = Picture.create(format.width(), format.height(), ColorSpace.YUV420J);
            // This library keeps samples as signed bytes around the middle.
            byte[] y = picture.getPlaneData(0);
            byte[] u = picture.getPlaneData(1);
            byte[] v = picture.getPlaneData(2);
            for (int i = 0; i < luma; i++) y[i] = (byte) (nv12[i] - 128);
            for (int i = 0; i < luma / 4; i++) {
                u[i] = (byte) (nv12[luma + i * 2] - 128);
                v[i] = (byte) (nv12[luma + i * 2 + 1] - 128);
            }
            scratch.clear();
            var frame = encoder.encodeFrame(picture, scratch);
            ByteBuffer data = ByteBuffer.allocate(frame.getData().remaining());
            data.put(frame.getData().duplicate()).flip();
            out.add(new Encoded(data, frame.isKeyFrame()));
        }
        return out;
    }

    private void collect() throws IOException {
        try {
            for (Encoded frame : pending.remove().get()) {
                track.addFrame(Packet.createPacket(frame.data(), written, format.fps(), 1, written,
                        frame.key() ? Packet.FrameType.KEY : Packet.FrameType.INTER, null));
                written++;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", interrupted);
        } catch (ExecutionException failed) {
            throw new IOException("The encoder failed: " + failed.getCause(), failed.getCause());
        }
    }

    @Override
    public void finish() throws IOException {
        try (channel) {
            submit();
            while (!pending.isEmpty()) collect();
            muxer.finish();
        } finally {
            workers.shutdownNow();
        }
    }

    @Override
    public void abort() {
        workers.shutdownNow();
        NIOUtils.closeQuietly(channel);
    }
}
