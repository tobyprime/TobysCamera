package dev.tobyscamera.common.protocol;

import java.util.Objects;

/** UTF-8 helpers for protocol strings whose limits are expressed in encoded bytes, not characters. */
public final class Utf8Strings {
    private Utf8Strings() {
    }

    /** Returns the number of bytes {@code value} occupies when encoded as UTF-8. */
    public static int encodedLength(String value) {
        Objects.requireNonNull(value, "value");
        int bytes = 0;
        for (int index = 0; index < value.length(); ) {
            int codePoint = value.codePointAt(index);
            bytes += encodedLength(codePoint);
            index += Character.charCount(codePoint);
        }
        return bytes;
    }

    /**
     * Returns the longest prefix of {@code value} whose UTF-8 encoding fits in {@code maxBytes}.
     * The cut never splits a code point, so a surrogate pair is either kept whole or dropped.
     */
    public static String truncate(String value, int maxBytes) {
        Objects.requireNonNull(value, "value");
        if (maxBytes < 0) throw new IllegalArgumentException("maxBytes must not be negative");
        int bytes = 0;
        for (int index = 0; index < value.length(); ) {
            int codePoint = value.codePointAt(index);
            int length = encodedLength(codePoint);
            if (bytes + length > maxBytes) return value.substring(0, index);
            bytes += length;
            index += Character.charCount(codePoint);
        }
        return value;
    }

    private static int encodedLength(int codePoint) {
        if (codePoint < 0x80) return 1;
        if (codePoint < 0x800) return 2;
        if (codePoint >= Character.MIN_SUPPLEMENTARY_CODE_POINT) return 4;
        // Unpaired surrogates are encoded by String.getBytes as a single '?' replacement byte.
        if (codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE) return 1;
        return 3;
    }
}
