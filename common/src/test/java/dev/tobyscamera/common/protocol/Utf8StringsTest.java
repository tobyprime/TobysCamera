package dev.tobyscamera.common.protocol;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class Utf8StringsTest {
    @Test
    void measuresEncodedBytesLikeTheProtocolEncoder() {
        // U+1D800 and U+2D800 are supplementary code points whose low 16 bits look like surrogates.
        for (String value : new String[] {"", "abc", "山谷日出", "📷 camera", "a\uD800b", "\uDC00x", "\uD836\uDC00", "\uD876\uDC00"}) {
            assertEquals(value.getBytes(StandardCharsets.UTF_8).length, Utf8Strings.encodedLength(value), value);
        }
    }

    @Test
    void keepsTextThatAlreadyFits() {
        assertSame("晨雾", Utf8Strings.truncate("晨雾", 6));
    }

    @Test
    void truncatesOnCodePointBoundaries() {
        assertEquals("晨", Utf8Strings.truncate("晨雾", 5));
        assertEquals("a", Utf8Strings.truncate("a📷", 4));
        assertEquals("a📷", Utf8Strings.truncate("a📷b", 5));
        assertEquals("", Utf8Strings.truncate("📷", 3));
        String extensionF = new String(Character.toChars(0x2D800));
        assertEquals("", Utf8Strings.truncate(extensionF, 3));
        assertEquals(extensionF.repeat(128), Utf8Strings.truncate(extensionF.repeat(200), PacketCodec.MAX_STRING_BYTES));
    }

    @Test
    void oversizedPresentationIsFittedSoUploadBeginAlwaysEncodes() {
        String name = "相".repeat(400);          // 1 200 bytes
        String description = "📷".repeat(300);   // 1 200 bytes
        PhotoPresentation fitted = new PhotoPresentation(name, description, true, false, true).fitToProtocolLimits();

        assertTrue(Utf8Strings.encodedLength(fitted.name()) <= PacketCodec.MAX_STRING_BYTES);
        assertTrue(Utf8Strings.encodedLength(fitted.description()) <= PacketCodec.MAX_STRING_BYTES);
        assertEquals(170, fitted.name().length());
        assertEquals(128, fitted.description().codePointCount(0, fitted.description().length()));
        assertDoesNotThrow(() -> PacketCodec.encode(new Packets.UploadBegin(1, 1, fitted)));
        assertEquals(new Packets.UploadBegin(1, 1, fitted), PacketCodec.decode(PacketCodec.encode(new Packets.UploadBegin(1, 1, fitted))));
    }

    @Test
    void fittingAPresentationWithinLimitsReturnsTheSameInstance() {
        PhotoPresentation presentation = new PhotoPresentation("晨雾", "山谷日出", false, true);
        assertSame(presentation, presentation.fitToProtocolLimits());
    }
}
