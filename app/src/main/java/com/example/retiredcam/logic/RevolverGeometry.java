package com.example.retiredcam.logic;

/**
 * Shared, testable proportions for the flat-vector six-chamber revolver silhouette and cartridges.
 * All values are relative to the drum radius or the cartridge bore radius as documented.
 */
public final class RevolverGeometry {
    public static final int CHAMBER_COUNT = 6;

    public static final float DRUM_RADIUS_RATIO = 0.49f;
    public static final float CHAMBER_ORBIT_TO_DRUM_RATIO = 0.60f;
    public static final float CHAMBER_RADIUS_TO_DRUM_RATIO = 0.235f;
    public static final float CASE_RIM_TO_CHAMBER_RATIO = 0.82f;
    public static final float EXTRACTOR_GROOVE_TO_RIM_RATIO = 0.88f;

    /** Subtle concave scallops: a 5% radial dip carved by a large shallow scoop at each gap. */
    public static final float FLUTE_DEPTH_RATIO = 0.05f;
    public static final float FLUTE_SCOOP_RADIUS_TO_DRUM_RATIO = 1.45f;
    public static final float FLUTE_SCOOP_CENTER_TO_DRUM_RATIO = 2.40f;

    /** Primer radii relative to the bore/cartridge radius. */
    public static final float PRIMER_LIVE_RADIUS_RATIO = 0.48f;
    public static final float PRIMER_BLIND_RADIUS_RATIO = 0.33f;
    public static final float DENT_TO_BLIND_PRIMER_RATIO = 0.38f;
    public static final float LABEL_TEXT_SIZE_TO_CHAMBER_RATIO = 0.24f;
    public static final float LABEL_MAX_WIDTH_TO_INNER_PRIMER_RATIO = 1.65f;

    /** Six-point extractor star and central ejector pin relative to the drum radius. */
    public static final float STAR_OUTER_TO_DRUM_RATIO = 0.132f;
    public static final float STAR_INNER_TO_OUTER_RATIO = 0.58f;
    public static final float EJECTOR_PIN_TO_DRUM_RATIO = 0.038f;
    public static final float EJECTOR_DOT_TO_DRUM_RATIO = 0.009f;

    private RevolverGeometry() {
    }

    public static float primerRadius(float chamberRadius, boolean liveMode) {
        if (chamberRadius <= 0f) {
            throw new IllegalArgumentException("chamberRadius must be positive");
        }
        return chamberRadius * (liveMode ? PRIMER_LIVE_RADIUS_RATIO : PRIMER_BLIND_RADIUS_RATIO);
    }

    public static float fluteValleyRadius(float drumRadius) {
        if (drumRadius <= 0f) {
            throw new IllegalArgumentException("drumRadius must be positive");
        }
        return drumRadius * (FLUTE_SCOOP_CENTER_TO_DRUM_RATIO - FLUTE_SCOOP_RADIUS_TO_DRUM_RATIO);
    }

    public static float fluteDepth(float drumRadius) {
        return drumRadius - fluteValleyRadius(drumRadius);
    }

    /**
     * Angular half-width of each concave scallop around its gap center.
     */
    public static float fluteHalfAngleDegrees() {
        double c = FLUTE_SCOOP_CENTER_TO_DRUM_RATIO;
        double r = FLUTE_SCOOP_RADIUS_TO_DRUM_RATIO;
        double cosine = (1.0 + c * c - r * r) / (2.0 * c);
        return (float) Math.toDegrees(Math.acos(cosine));
    }
}
