package com.xshonsi.cobbleroyale.service.journal;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Objects;

/** Streams a checkpoint through CRC-protected, numbered segments and one SHA-256 commit frame. */
final class JournalCheckpoint {
    private static final int SEGMENT_BYTES = 64 * 1024;
    private static final int PREFIX_BYTES = 1 + Integer.BYTES;
    private static final byte DATA = 1;
    private static final byte COMMIT = 2;
    private static final int DIGEST_BYTES = 32;

    private JournalCheckpoint() {}

    @FunctionalInterface
    interface Encoder {
        void write(DataOutputStream output) throws IOException;
    }

    @FunctionalInterface
    interface Decoder {
        void read(DataInputStream input) throws IOException;
    }

    static void write(FileChannel target, byte[] header, Encoder encoder) throws IOException {
        var segments = new SegmentOutput(target, digest(header));
        encoder.write(new DataOutputStream(segments));
        segments.finish();
    }

    static void read(FileChannel source, byte[] header, Decoder decoder) throws IOException {
        var segments = new SegmentInput(source, digest(header));
        decoder.read(new DataInputStream(segments));
        segments.finish();
    }

    private static MessageDigest digest(byte[] header) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(header);
            return digest;
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable on this JVM", error);
        }
    }

    private static final class SegmentOutput extends OutputStream {
        private final FileChannel channel;
        private final MessageDigest digest;
        private final ByteBuffer segment = ByteBuffer.allocate(PREFIX_BYTES + SEGMENT_BYTES);
        private int index;

        SegmentOutput(FileChannel channel, MessageDigest digest) {
            this.channel = channel;
            this.digest = digest;
            segment.position(PREFIX_BYTES);
        }

        @Override
        public void write(int value) throws IOException {
            if (!segment.hasRemaining()) {
                flushSegment();
            }
            segment.put((byte) value);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            while (length > 0) {
                if (!segment.hasRemaining()) {
                    flushSegment();
                }
                int count = Math.min(segment.remaining(), length);
                segment.put(bytes, offset, count);
                offset += count;
                length -= count;
            }
        }

        private void flushSegment() throws IOException {
            segment.put(0, DATA).putInt(1, index++);
            byte[] payload = Arrays.copyOf(segment.array(), segment.position());
            digest.update(payload);
            JournalFrames.writeFully(channel, JournalFrames.encode(payload));
            segment.position(PREFIX_BYTES);
        }

        void finish() throws IOException {
            if (segment.position() > PREFIX_BYTES) {
                flushSegment();
            }
            byte[] commit = ByteBuffer.allocate(PREFIX_BYTES + DIGEST_BYTES)
                    .put(COMMIT).putInt(index).put(digest.digest()).array();
            JournalFrames.writeFully(channel, JournalFrames.encode(commit));
        }
    }

    private static final class SegmentInput extends InputStream {
        private final FileChannel channel;
        private final MessageDigest digest;
        private ByteBuffer segment = ByteBuffer.allocate(0);
        private int index;

        SegmentInput(FileChannel channel, MessageDigest digest) {
            this.channel = channel;
            this.digest = digest;
        }

        @Override
        public int read() throws IOException {
            ensureData();
            return Byte.toUnsignedInt(segment.get());
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            if (length == 0) {
                return 0;
            }
            ensureData();
            int count = Math.min(length, segment.remaining());
            segment.get(bytes, offset, count);
            return count;
        }

        private void ensureData() throws IOException {
            if (segment.hasRemaining()) {
                return;
            }
            byte[] payload = JournalFrames.read(channel, PREFIX_BYTES + SEGMENT_BYTES);
            segment = ByteBuffer.wrap(payload);
            if (payload.length <= PREFIX_BYTES || segment.get() != DATA || segment.getInt() != index++) {
                throw new IOException("Invalid casino checkpoint segment sequence");
            }
            digest.update(payload);
        }

        void finish() throws IOException {
            byte[] expected = digest.digest();
            ByteBuffer commit = ByteBuffer.wrap(JournalFrames.read(channel, PREFIX_BYTES + DIGEST_BYTES));
            if (segment.hasRemaining() || commit.remaining() != PREFIX_BYTES + DIGEST_BYTES
                    || commit.get() != COMMIT || commit.getInt() != index
                    || !MessageDigest.isEqual(expected, Arrays.copyOfRange(commit.array(), PREFIX_BYTES, commit.capacity()))) {
                throw new IOException("Invalid casino checkpoint commit");
            }
        }
    }
}
