package com.skillquest.android

import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.theme.SkillQuestDesignTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesignTokensThemeTest {

    @Test
    fun explorerThemeEnforces64DpTouchTargetAndAudioInstructionsDefault() {
        val explorer = SkillQuestDesignTokens.forAgeGroup(AgeGroup.EXPLORER_4_6)
        assertTrue("Explorer touch targets must be >= 64dp", explorer.minTouchTargetDp >= 64)
        assertTrue("Explorer audio instructions default ON", explorer.audioInstructionsDefault)
    }

    @Test
    fun adventurerAndChampionThemesHaveDistinctAgeAppropriateSizing() {
        val adventurer = SkillQuestDesignTokens.forAgeGroup(AgeGroup.ADVENTURER_7_9)
        val champion = SkillQuestDesignTokens.forAgeGroup(AgeGroup.CHAMPION_10_13)

        assertEquals(52, adventurer.minTouchTargetDp)
        assertFalse(adventurer.audioInstructionsDefault)

        assertEquals(44, champion.minTouchTargetDp)
        assertFalse(champion.audioInstructionsDefault)
        assertTrue(explorerHasLargerRadiusThan(adventurer.cornerRadiusDp, champion.cornerRadiusDp))
    }

    private fun explorerHasLargerRadiusThan(advRadius: Int, champRadius: Int): Boolean =
        SkillQuestDesignTokens.explorer4To6.cornerRadiusDp > advRadius && advRadius > champRadius
}
