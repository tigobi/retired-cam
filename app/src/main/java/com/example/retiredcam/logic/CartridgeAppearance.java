package com.example.retiredcam.logic;

/**
 * Muted metallic/enamel cartridge finishes keyed by film style. The 12 o'clock firing accent stays
 * reserved to the UI; these colors only identify the cartridge rim and optional primer marker.
 */
public final class CartridgeAppearance {
    private static final int FALLBACK_LIVE_RIM = 0xFFC6A258;
    private static final int FALLBACK_SPENT_RIM = 0xFF4F442C;

    private CartridgeAppearance() {
    }

    public static int liveRimColor(FilmStyle style) {
        if (style == null) {
            return FALLBACK_LIVE_RIM;
        }
        switch (style) {
            case EXP_98:
                return 0xFFB87492;
            case CONTAX_T2:
                return 0xFFC6A258;
            case POLAROID_SX70:
                return 0xFF7BA89A;
            case CINE_800T:
                return 0xFF5C95AA;
            case CCD_2005:
                return 0xFF8CA4C2;
            case HOLGA_2X:
            default:
                return 0xFFA68B5B;
        }
    }

    public static int spentRimColor(FilmStyle style) {
        if (style == null) {
            return FALLBACK_SPENT_RIM;
        }
        switch (style) {
            case EXP_98:
                return 0xFF4A333E;
            case CONTAX_T2:
                return 0xFF4F442C;
            case POLAROID_SX70:
                return 0xFF344742;
            case CINE_800T:
                return 0xFF2B3F47;
            case CCD_2005:
                return 0xFF3B4450;
            case HOLGA_2X:
            default:
                return 0xFF443B2B;
        }
    }

    public static boolean hasDoubleRing(FilmStyle style) {
        return style == FilmStyle.HOLGA_2X;
    }

    /** Crimson primer center for CINE_800T, or 0 when the neutral primer is kept. */
    public static int primerAccentColor(FilmStyle style) {
        return style == FilmStyle.CINE_800T ? 0xFFD93829 : 0;
    }

    /** Muted crimson primer center for spent CINE_800T, or 0 when the neutral primer is kept. */
    public static int spentPrimerAccentColor(FilmStyle style) {
        return style == FilmStyle.CINE_800T ? 0xFF5A2420 : 0;
    }
}
