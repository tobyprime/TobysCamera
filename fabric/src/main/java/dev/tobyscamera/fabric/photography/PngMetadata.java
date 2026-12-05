package dev.tobyscamera.fabric.photography;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.CRC32;

/** Inserts UTF-8 iTXt metadata chunks into a PNG without re-encoding the image. */
final class PngMetadata {
    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private PngMetadata() {
    }

    static byte[] withText(byte[] png, Map<String, String> entries) throws IOException {
        if (png == null || png.length < SIGNATURE.length) throw new IOException("Invalid PNG data");
        for (int i = 0; i < SIGNATURE.length; i++) {
            if (png[i] != SIGNATURE[i]) throw new IOException("Invalid PNG signature");
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream(png.length + 2048);
        out.write(png, 0, SIGNATURE.length);
        int position = SIGNATURE.length;
        boolean inserted = false;
        while (position + 12 <= png.length) {
            int length = readInt(png, position);
            if (length < 0 || position + 12 + length > png.length) throw new IOException("Malformed PNG chunk");
            String type = new String(png, position + 4, 4, StandardCharsets.ISO_8859_1);
            out.write(png, position, 12 + length);
            position += 12 + length;
            if (!inserted && type.equals("IHDR")) {
                for (Map.Entry<String, String> entry : entries.entrySet()) {
                    writeTextChunk(out, entry.getKey(), entry.getValue());
                }
                inserted = true;
            }
        }
        if (!inserted) throw new IOException("PNG has no IHDR chunk");
        return out.toByteArray();
    }

    private static void writeTextChunk(ByteArrayOutputStream out, String keyword, String text) {
        String value = text == null ? "" : text;
        byte[] keywordBytes = keyword.getBytes(StandardCharsets.ISO_8859_1);
        byte[] textBytes = value.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream data = new ByteArrayOutputStream(keywordBytes.length + textBytes.length + 5);
        data.writeBytes(keywordBytes);
        // iTXt: keyword terminator, uncompressed flag, compression method, empty language
        // tag terminator, empty translated keyword terminator, then UTF-8 text.
        data.write(0);
        data.write(0);
        data.write(0);
        data.write(0);
        data.write(0);
        data.writeBytes(textBytes);
        byte[] dataBytes = data.toByteArray();

        writeInt(out, dataBytes.length);
        out.writeBytes("iTXt".getBytes(StandardCharsets.ISO_8859_1));
        out.writeBytes(dataBytes);
        CRC32 crc = new CRC32();
        crc.update("iTXt".getBytes(StandardCharsets.ISO_8859_1));
        crc.update(dataBytes);
        writeInt(out, (int) crc.getValue());
    }

    private static int readInt(byte[] bytes, int offset) {
        return (bytes[offset] << 24) | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8) | (bytes[offset + 3] & 0xFF);
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value >>> 24);
        out.write(value >>> 16);
        out.write(value >>> 8);
        out.write(value);
    }
}
