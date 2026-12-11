package dev.tobyscamera.common.protocol;

import java.util.Objects;

public record PhotoPresentation(String name, String description, boolean publicAddress, boolean publicPhotographer, boolean publicCapturedTime) {
    public static final PhotoPresentation DEFAULT = new PhotoPresentation("", "", true, true, true);

    public PhotoPresentation(String name, String description, boolean publicAddress, boolean publicPhotographer) {
        this(name, description, publicAddress, publicPhotographer, true);
    }

    public PhotoPresentation {
        name = Objects.requireNonNull(name, "name").trim();
        description = Objects.requireNonNull(description, "description").trim();
    }

    /**
     * Returns a copy whose name and description fit the protocol string limit, so encoding an
     * {@link Packets.UploadBegin} can never fail on user-entered text.
     */
    public PhotoPresentation fitToProtocolLimits() {
        String fittedName = Utf8Strings.truncate(name, PacketCodec.MAX_STRING_BYTES);
        String fittedDescription = Utf8Strings.truncate(description, PacketCodec.MAX_STRING_BYTES);
        if (fittedName.equals(name) && fittedDescription.equals(description)) return this;
        return new PhotoPresentation(fittedName, fittedDescription, publicAddress, publicPhotographer, publicCapturedTime);
    }
}
