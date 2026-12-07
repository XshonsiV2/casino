package com.xshonsi.cobbleroyale.service.journal;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.zip.CRC32C;

final class JournalFrames {
    static final int HEADER_BYTES = 2 * Integer.BYTES;
    static final int MAX_PAYLOAD_BYTES = 2 * 1024 * 1024;

    private JournalFrames() {}

    static ByteBuffer encode(byte[] payload) {
        return ByteBuffer.allocate(HEADER_BYTES + payload.length)
                .putInt(payload.length).putInt(checksum(payload)).put(payload).flip();
    }

    static byte[] read(FileChannel channel, int maxPayload) throws IOException {
        long start = channel.position();
        ByteBuffer header = ByteBuffer.allocate(HEADER_BYTES);
        readFully(channel, header);
        int length = header.getInt();
        int checksum = header.getInt();
        if (length <= 0 || length > maxPayload) {
            throw new IOException("Invalid casino journal frame length at " + start);
        }
        if (channel.size() - channel.position() < length) {
            throw new EOFException("Incomplete casino journal frame at " + start);
        }
        byte[] payload = new byte[length];
        readFully(channel, ByteBuffer.wrap(payload));
        if (checksum(payload) != checksum) {
            throw new IOException("Invalid casino journal checksum at " + start);
        }
        return payload;
    }

    static void readFully(FileChannel channel, ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) == -1) {
                throw new EOFException("Unexpected end of casino journal");
            }
        }
        buffer.flip();
    }

    static void writeFully(FileChannel channel, ByteBuffer buffer) throws IOException {
        while (buffer.hasRemaining()) {
            channel.write(buffer);
        }
    }

    private static int checksum(byte[] payload) {
        CRC32C checksum = new CRC32C();
        checksum.update(payload);
        return (int) checksum.getValue();
    }
}
