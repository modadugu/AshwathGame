package com.skillquest.core.theme

import com.skillquest.core.domain.AgeGroup

data class ThemePaletteTokens(
    val label: String,
    val minTouchTargetDp: Int,
    val cornerRadiusDp: Int,
    val bodyFontSizeSp: Int,
    val headlineFontSizeSp: Int,
    val audioInstructionsDefault: Boolean,
    val backgroundHex: Long,
    val surfaceHex: Long,
    val primaryHex: Long,
    val onPrimaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long,
    val textPrimaryHex: Long,
    val textSecondaryHex: Long,
    val tokenGoldHex: Long,
    val successHex: Long,
    val dangerHex: Long
)

object SkillQuestDesignTokens {
    val explorer4To6 = ThemePaletteTokens(
        label = "Explorer (Ages 4-5)",
        minTouchTargetDp = 64,
        cornerRadiusDp = 24,
        bodyFontSizeSp = 20,
        headlineFontSizeSp = 30,
        audioInstructionsDefault = true,
        backgroundHex = 0xFFFFF9EB,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFFFF6B35,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFF2EC4B6,
        accentHex = 0xFFFFBF69,
        textPrimaryHex = 0xFF1F2937,
        textSecondaryHex = 0xFF4B5563,
        tokenGoldHex = 0xFFF59E0B,
        successHex = 0xFF10B981,
        dangerHex = 0xFFEF4444
    )

    val builder6To7 = ThemePaletteTokens(
        label = "Builder (Ages 6-7)",
        minTouchTargetDp = 58,
        cornerRadiusDp = 20,
        bodyFontSizeSp = 18,
        headlineFontSizeSp = 28,
        audioInstructionsDefault = true,
        backgroundHex = 0xFFF0FDF4,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFF059669,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFF0EA5E9,
        accentHex = 0xFFF59E0B,
        textPrimaryHex = 0xFF14532D,
        textSecondaryHex = 0xFF475569,
        tokenGoldHex = 0xFFD97706,
        successHex = 0xFF10B981,
        dangerHex = 0xFFEF4444
    )

    val adventurer7To9 = ThemePaletteTokens(
        label = "Adventurer (Ages 8-9)",
        minTouchTargetDp = 52,
        cornerRadiusDp = 18,
        bodyFontSizeSp = 17,
        headlineFontSizeSp = 26,
        audioInstructionsDefault = false,
        backgroundHex = 0xFFF0F7FF,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFF2563EB,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFF8B5CF6,
        accentHex = 0xFFF59E0B,
        textPrimaryHex = 0xFF0F172A,
        textSecondaryHex = 0xFF475569,
        tokenGoldHex = 0xFFD97706,
        successHex = 0xFF059669,
        dangerHex = 0xFFDC2626
    )

    val pioneer10To11 = ThemePaletteTokens(
        label = "Pioneer (Ages 10-11)",
        minTouchTargetDp = 48,
        cornerRadiusDp = 15,
        bodyFontSizeSp = 16,
        headlineFontSizeSp = 25,
        audioInstructionsDefault = false,
        backgroundHex = 0xFFF5F3FF,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFF7C3AED,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFFEC4899,
        accentHex = 0xFF06B6D4,
        textPrimaryHex = 0xFF1E1B4B,
        textSecondaryHex = 0xFF475569,
        tokenGoldHex = 0xFFD97706,
        successHex = 0xFF059669,
        dangerHex = 0xFFDC2626
    )

    val champion10To13 = ThemePaletteTokens(
        label = "Champion (Ages 12-13)",
        minTouchTargetDp = 44,
        cornerRadiusDp = 12,
        bodyFontSizeSp = 15,
        headlineFontSizeSp = 24,
        audioInstructionsDefault = false,
        backgroundHex = 0xFF0F172A,
        surfaceHex = 0xFF1E293B,
        primaryHex = 0xFF38BDF8,
        onPrimaryHex = 0xFF082F49,
        secondaryHex = 0xFFA78BFA,
        accentHex = 0xFF34D399,
        textPrimaryHex = 0xFFF8FAFC,
        textSecondaryHex = 0xFF94A3B8,
        tokenGoldHex = 0xFFFBBF24,
        successHex = 0xFF10B981,
        dangerHex = 0xFFF87171
    )

    val parentControl = ThemePaletteTokens(
        label = "Parent Control Center",
        minTouchTargetDp = 44,
        cornerRadiusDp = 10,
        bodyFontSizeSp = 15,
        headlineFontSizeSp = 22,
        audioInstructionsDefault = false,
        backgroundHex = 0xFFF8FAFC,
        surfaceHex = 0xFFFFFFFF,
        primaryHex = 0xFF0F172A,
        onPrimaryHex = 0xFFFFFFFF,
        secondaryHex = 0xFF334155,
        accentHex = 0xFF0284C7,
        textPrimaryHex = 0xFF0F172A,
        textSecondaryHex = 0xFF64748B,
        tokenGoldHex = 0xFFB45309,
        successHex = 0xFF15803D,
        dangerHex = 0xFFB91C1C
    )

    fun forAgeGroup(ageGroup: AgeGroup): ThemePaletteTokens = when (ageGroup) {
        AgeGroup.EXPLORER_4_6 -> explorer4To6
        AgeGroup.BUILDER_6_7 -> builder6To7
        AgeGroup.ADVENTURER_7_9 -> adventurer7To9
        AgeGroup.PIONEER_10_11 -> pioneer10To11
        AgeGroup.CHAMPION_10_13 -> champion10To13
    }
}
