package dev.tobyscamera.fabric.photography;

/** Common photographic sensor formats with full-frame-equivalent dimensions. */
public enum SensorFormat {
    FULL_FRAME("full_frame", 36.0f, 24.0f, 0.030f),
    APS_C("aps_c", 23.6f, 15.6f, 0.020f),
    MICRO_FOUR_THIRDS("mft", 17.3f, 13.0f, 0.015f),
    ONE_INCH("one_inch", 13.2f, 8.8f, 0.011f),
    MEDIUM_FORMAT("medium_format", 53.4f, 40.0f, 0.045f);

    public static final float FULL_FRAME_AREA = 36.0f * 24.0f;

    private final String id;
    private final float widthMm;
    private final float heightMm;
    private final float cocLimitMm;

    SensorFormat(String id, float widthMm, float heightMm, float cocLimitMm) {
        this.id = id;
        this.widthMm = widthMm;
        this.heightMm = heightMm;
        this.cocLimitMm = cocLimitMm;
    }

    public String id() {
        return id;
    }

    public float widthMm() {
        return widthMm;
    }

    public float heightMm() {
        return heightMm;
    }

    public float cocLimitMm() {
        return cocLimitMm;
    }

    public String displayName() {
        return switch (this) {
            case FULL_FRAME -> "Full frame";
            case APS_C -> "APS-C";
            case MICRO_FOUR_THIRDS -> "MFT";
            case ONE_INCH -> "1-inch";
            case MEDIUM_FORMAT -> "Medium format";
        };
    }

    public float areaScale() {
        return (widthMm * heightMm) / FULL_FRAME_AREA;
    }

    public static SensorFormat fromId(String id) {
        if (id != null) {
            for (SensorFormat format : values()) {
                if (format.id.equalsIgnoreCase(id) || format.name().equalsIgnoreCase(id)) return format;
            }
        }
        return FULL_FRAME;
    }
}
