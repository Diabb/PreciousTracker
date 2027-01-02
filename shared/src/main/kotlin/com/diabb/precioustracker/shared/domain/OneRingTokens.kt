package com.diabb.precioustracker.shared.domain

/**
 * Shared Tengwar inscription, thermal dark forged-metal palette, and arc geometry tokens
 * used by both `:wear` (`OneRingProgressIndicator`) and `:phone` (`MobileOneRingIndicator`).
 */
object OneRingTokens {
    // Original motto encoded for Tengwar Annatar Italic (tngani.ttf, Dan Smith layout):
    // "PreciousTracker · One Ring to keep them warm, and in the daily routine bind them"
    const val INSCRIPTION =
        "q7AR`N8 17zE6R= y5^ 7b% 1`M z~Vq 4t\$ y6Et= 5#2 5% 4`V 2lDj`B 7.J1~B5 w5%2 4t\$"

    const val FULL_CIRCLE_START_ANGLE = 90f
    const val FULL_CIRCLE_SWEEP_ANGLE = 359.5f
    const val ARC_FILL_RATIO = 0.96f
    const val FULL_CIRCLE_INSET_RATIO = 0.080f
    const val FULL_CIRCLE_TEXT_SIZE_RATIO = 0.056f
    const val FULL_CIRCLE_V_OFFSET_RATIO = 0.20f

    const val EMBER_BLUR_RADIUS_PX = 16f
    const val GLOW_BLUR_RADIUS_PX = 12f
    const val EMBER_STROKE_WIDTH_PX = 3.4f
    const val GLOW_STROKE_WIDTH_PX = 2.0f
    const val CORE_FEATHER_DEG = 34f
    const val GLOW_FEATHER_DEG = 42f
    const val EMBER_FEATHER_DEG = 50f
    const val SOFT_FEATHER_DEG = 28f
    const val MIN_TEXT_SIZE_PX = 16f
    const val PROGRESS_EPSILON = 0.001f
    const val PROGRESS_FULL = 0.999f
    const val MIN_ACTIVE_IGNITION = 0.015f
    const val SHADER_QUANTIZE_STEPS = 100
    const val SHADER_MID_RATIO = 0.62f

    // Thermal forged-metal palette (zero green — pure copper-bronze to white-hot incandescent gold)
    const val INACTIVE_COPPER_BRONZE = 0xFF5A3B22.toInt()
    const val EMBER_OUTER_RED_ORANGE = 0xFFD84300.toInt()
    const val ACTIVE_GLOW_ORANGE = 0xFFFF6D00.toInt()
    const val CORE_MOLTEN_AMBER = 0xFFFFB300.toInt()
    const val CORE_INCANDESCENT_GOLD = 0xFFFFD54F.toInt()
    const val CORE_WHITE_HOT_GOLD = 0xFFFFF5CC.toInt()
    const val CORE_FEATHER_AMBER = 0xBFFF9E00.toInt()
    const val CORE_FEATHER_ORANGE = 0x4DFF6D00.toInt()
    const val CORE_FEATHER_TRANSPARENT = 0x00D84300
    const val OVERTIME_EMBER_CRIMSON = 0xFFB71C1C.toInt()
    const val OVERTIME_GLOW_RED = 0xFFFF5252.toInt()
    const val OVERTIME_CORE_CORAL = 0xFFFFCDD2.toInt()
    const val PAUSED_COOLED_BRONZE = 0xFFC88A4B.toInt()
}
