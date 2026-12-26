package com.skillquest.core.rewards

import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.CosmeticCategory
import com.skillquest.core.domain.CosmeticShopItemView
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EquippedCosmeticsView
import com.skillquest.core.domain.MascotProgressionView
import com.skillquest.core.domain.MascotStageView
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.tokens.TokenLedgerEngine
import com.skillquest.db.SkillQuestDatabase

/**
 * In-app Avatar Accessories, Collectible Title Badges, Adventure Card Themes, and
 * XP-driven Evolving Mascot Progression so kids enjoy immediate, motivating rewards
 * even without Screen Time enforcement enabled.
 */
class CosmeticAndMascotEngine(
    private val db: SkillQuestDatabase,
    private val tokens: TokenLedgerEngine,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {
    private data class CosmeticDefinition(
        val itemId: String,
        val category: CosmeticCategory,
        val title: String,
        val subtitle: String,
        val emoji: String,
        val tokenCost: Long
    )

    private data class MascotSpecies(
        val avatarKey: String,
        val speciesName: String,
        val stageEmojis: List<String>,
        val stageTitles: List<String>
    )

    companion object {
        private val CATALOG: List<CosmeticDefinition> = listOf(
            // Avatar Accessories perched on the AvatarMedallion
            CosmeticDefinition("acc-star-cap", CosmeticCategory.ACCESSORY, "Star Explorer Cap", "Sporty cap for rising adventurers", "🧢", 15L),
            CosmeticDefinition("acc-cool-shades", CosmeticCategory.ACCESSORY, "Turbo Shades", "Cool shades for fast thinkers", "🕶️", 20L),
            CosmeticDefinition("acc-wizard-hat", CosmeticCategory.ACCESSORY, "Math Wizard Hat", "Sparkling hat of puzzle mastery", "🧙", 30L),
            CosmeticDefinition("acc-royal-crown", CosmeticCategory.ACCESSORY, "Golden Crown", "Royal crown for quest champions", "👑", 45L),
            CosmeticDefinition("acc-galaxy-halo", CosmeticCategory.ACCESSORY, "Galaxy Orbit", "Floating ringed planet badge", "🪐", 60L),

            // Collectible Profile Title Badges
            CosmeticDefinition("badge-quiz-whiz", CosmeticCategory.TITLE_BADGE, "Quiz Whiz", "Show off your lightning brain", "⚡", 15L),
            CosmeticDefinition("badge-rocket-scholar", CosmeticCategory.TITLE_BADGE, "Rocket Scholar", "Blasting through every world", "🚀", 25L),
            CosmeticDefinition("badge-logic-dragon", CosmeticCategory.TITLE_BADGE, "Logic Master", "Unstoppable puzzle solver", "🐉", 35L),
            CosmeticDefinition("badge-rainbow-genius", CosmeticCategory.TITLE_BADGE, "Rainbow Genius", "Bright ideas across all skills", "🦄", 50L),
            CosmeticDefinition("badge-grand-champion", CosmeticCategory.TITLE_BADGE, "Grand Champion", "Elite Clocky the Finder legend title", "🏆", 75L),

            // Hero Header Card Themes
            CosmeticDefinition("theme-volcano", CosmeticCategory.CARD_THEME, "Volcano Sunset", "Fiery orange & berry hero glow", "🌋", 20L),
            CosmeticDefinition("theme-ocean", CosmeticCategory.CARD_THEME, "Deep Ocean Neon", "Electric teal & sapphire waves", "🌊", 25L),
            CosmeticDefinition("theme-nebula", CosmeticCategory.CARD_THEME, "Cosmic Nebula", "Starlight violet & magenta sky", "🌌", 35L),
            CosmeticDefinition("theme-aurora", CosmeticCategory.CARD_THEME, "Aurora Rainbow", "Shimmering emerald, gold & pink", "🌈", 55L)
        )

        private val STAGE_THRESHOLDS = listOf(50L, 150L, 350L, 650L, 1000L)
        private val STAGE_PERKS = listOf(
            "Evolves into Stage 1 Companion",
            "Unlocks Stage 2 Buddy Aura",
            "Supercharged Quest Companion",
            "Galactic Explorer Companion",
            "Mythic Legend Companion!"
        )

        private val SPECIES_BY_AVATAR: Map<String, MascotSpecies> = mapOf(
            "fox-explorer" to MascotSpecies(
                avatarKey = "fox-explorer",
                speciesName = "Fox Explorer",
                stageEmojis = listOf("🦊", "🦊✨", "🦊🔥", "🦊🚀", "🦊👑"),
                stageTitles = listOf("Scout Kit", "Trailblazer Fox", "Blaze Runner", "Starlight Fox", "Golden Kitsune")
            ),
            "owl-scholar" to MascotSpecies(
                avatarKey = "owl-scholar",
                speciesName = "Owl Scholar",
                stageEmojis = listOf("🐣", "🦉", "🦉✨", "🦉🔮", "🦉👑"),
                stageTitles = listOf("Curious Owlet", "Wise Scholar", "Arcane Owl", "Cosmic Sage", "Grand Arch-Owl")
            ),
            "astro-nova" to MascotSpecies(
                avatarKey = "astro-nova",
                speciesName = "Astro Nova",
                stageEmojis = listOf("🛰️", "🚀", "🚀✨", "🛸", "🌟🚀"),
                stageTitles = listOf("Cadet Probe", "Star Hopper", "Hyper Rocket", "Warp Cruiser", "Supernova Captain")
            ),
            "knight-valor" to MascotSpecies(
                avatarKey = "knight-valor",
                speciesName = "Knight Valor",
                stageEmojis = listOf("🛡️", "⚔️", "🦁", "🐉", "👑⚔️"),
                stageTitles = listOf("Brave Squire", "Quest Knight", "Lionheart Hero", "Dragon Guardian", "Mythic Paladin")
            ),
            "robo-spark" to MascotSpecies(
                avatarKey = "robo-spark",
                speciesName = "Robo Spark",
                stageEmojis = listOf("🤖", "🤖⚡", "🦾", "🤖🚀", "🤖👑"),
                stageTitles = listOf("Mini Bot", "Turbo Spark", "Mecha Ace", "Quantum Droid", "Hyper Nova Bot")
            ),
            "dolphin-wave" to MascotSpecies(
                avatarKey = "dolphin-wave",
                speciesName = "Dolphin Wave",
                stageEmojis = listOf("🐠", "🐬", "🐬🌊", "🐋✨", "🐬👑"),
                stageTitles = listOf("Reef Splasher", "Wave Surfer", "Tidal Sprinter", "Ocean Voyager", "Poseidon Legend")
            )
        )
    }

    fun listCosmeticShopForChild(childContext: ChildContext): List<CosmeticShopItemView> {
        val wallet = db.skillQuestQueries.selectWalletByChild(childContext.familyId, childContext.childId)
            .executeAsOneOrNull()
        val available = wallet?.available_balance ?: 0L
        val unlockedIds = db.skillQuestQueries.selectUnlockedCosmeticsByChild(
            familyId = childContext.familyId,
            childId = childContext.childId
        ).executeAsList().map { it.item_id }.toSet()
        val equippedByCategory = db.skillQuestQueries.selectEquippedCosmeticsByChild(
            familyId = childContext.familyId,
            childId = childContext.childId
        ).executeAsList().associate { it.category to it.item_id }

        return CATALOG.map { item ->
            val unlocked = item.itemId in unlockedIds
            val equipped = equippedByCategory[item.category.name] == item.itemId
            CosmeticShopItemView(
                itemId = item.itemId,
                category = item.category,
                title = item.title,
                subtitle = item.subtitle,
                emoji = item.emoji,
                tokenCost = item.tokenCost,
                isUnlocked = unlocked,
                isEquipped = equipped,
                canAfford = unlocked || available >= item.tokenCost
            )
        }
    }

    fun getEquippedCosmetics(familyId: String, childId: String): EquippedCosmeticsView {
        val equippedMap = db.skillQuestQueries.selectEquippedCosmeticsByChild(
            familyId = familyId,
            childId = childId
        ).executeAsList().associate { it.category to it.item_id }

        val acc = equippedMap[CosmeticCategory.ACCESSORY.name]?.let { id -> CATALOG.firstOrNull { it.itemId == id } }
        val badge = equippedMap[CosmeticCategory.TITLE_BADGE.name]?.let { id -> CATALOG.firstOrNull { it.itemId == id } }
        val theme = equippedMap[CosmeticCategory.CARD_THEME.name]?.let { id -> CATALOG.firstOrNull { it.itemId == id } }

        return EquippedCosmeticsView(
            accessoryId = acc?.itemId,
            accessoryEmoji = acc?.emoji,
            accessoryTitle = acc?.title,
            titleBadgeId = badge?.itemId,
            titleBadgeEmoji = badge?.emoji,
            titleBadgeLabel = badge?.title,
            cardThemeId = theme?.itemId,
            cardThemeTitle = theme?.title
        )
    }

    suspend fun unlockCosmeticItem(
        childContext: ChildContext,
        itemId: String
    ): DomainResult<CosmeticShopItemView> {
        val item = CATALOG.firstOrNull { it.itemId == itemId }
            ?: return DomainResult.Failure(DomainError.NotFound("Cosmetic item '$itemId' not found"))

        val alreadyUnlocked = db.skillQuestQueries.selectUnlockedCosmeticsByChild(
            familyId = childContext.familyId,
            childId = childContext.childId
        ).executeAsList().any { it.item_id == itemId }

        if (!alreadyUnlocked) {
            val spendRes = tokens.postInstantCosmeticSpend(
                familyId = childContext.familyId,
                childId = childContext.childId,
                amount = item.tokenCost,
                itemId = item.itemId,
                itemTitle = item.title
            )
            if (spendRes is DomainResult.Failure) {
                return spendRes
            }
        }

        val nowStr = clock.nowUtc().toString()
        db.transaction {
            db.skillQuestQueries.insertUnlockedCosmetic(
                familyId = childContext.familyId,
                childId = childContext.childId,
                itemId = item.itemId,
                category = item.category.name,
                unlockedAt = nowStr
            )
            db.skillQuestQueries.upsertEquippedCosmetic(
                familyId = childContext.familyId,
                childId = childContext.childId,
                category = item.category.name,
                itemId = item.itemId,
                updatedAt = nowStr
            )
            if (!alreadyUnlocked) {
                db.skillQuestQueries.insertAuditLog(
                    id = ids.newUuid(),
                    familyId = childContext.familyId,
                    actor = "CHILD:${childContext.childId}",
                    action = "COSMETIC_UNLOCKED",
                    resourceType = "COSMETIC",
                    resourceId = item.itemId,
                    beforeJson = null,
                    afterJson = """{"title":"${item.title}","category":"${item.category.name}","tokenCost":${item.tokenCost}}""",
                    createdAt = nowStr
                )
            }
        }

        return DomainResult.Success(
            CosmeticShopItemView(
                itemId = item.itemId,
                category = item.category,
                title = item.title,
                subtitle = item.subtitle,
                emoji = item.emoji,
                tokenCost = item.tokenCost,
                isUnlocked = true,
                isEquipped = true,
                canAfford = true
            )
        )
    }

    fun equipCosmeticItem(
        childContext: ChildContext,
        itemId: String
    ): DomainResult<EquippedCosmeticsView> {
        val item = CATALOG.firstOrNull { it.itemId == itemId }
            ?: return DomainResult.Failure(DomainError.NotFound("Cosmetic item '$itemId' not found"))
        val unlocked = db.skillQuestQueries.selectUnlockedCosmeticsByChild(
            familyId = childContext.familyId,
            childId = childContext.childId
        ).executeAsList().any { it.item_id == itemId }
        if (!unlocked) {
            return DomainResult.Failure(DomainError.Conflict("Unlock '${item.title}' first before equipping it"))
        }

        db.skillQuestQueries.upsertEquippedCosmetic(
            familyId = childContext.familyId,
            childId = childContext.childId,
            category = item.category.name,
            itemId = item.itemId,
            updatedAt = clock.nowUtc().toString()
        )
        return DomainResult.Success(getEquippedCosmetics(childContext.familyId, childContext.childId))
    }

    fun unequipCosmeticCategory(
        childContext: ChildContext,
        category: CosmeticCategory
    ): DomainResult<EquippedCosmeticsView> {
        db.skillQuestQueries.deleteEquippedCosmeticByCategory(
            familyId = childContext.familyId,
            childId = childContext.childId,
            category = category.name
        )
        return DomainResult.Success(getEquippedCosmetics(childContext.familyId, childContext.childId))
    }

    fun getMascotProgression(familyId: String, childId: String): DomainResult<MascotProgressionView> {
        val child = db.skillQuestQueries.selectChildById(familyId = familyId, childId = childId)
            .executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Child $childId not found"))
        val avatarKey = child.avatar_preset_id
        val species = SPECIES_BY_AVATAR[avatarKey] ?: SPECIES_BY_AVATAR.getValue("fox-explorer")
        val lifetimeTokens = db.skillQuestQueries.selectWalletByChild(familyId = familyId, childId = childId)
            .executeAsOneOrNull()?.total_earned?.coerceAtLeast(0L) ?: 0L

        var currentIdx = -1
        for (i in STAGE_THRESHOLDS.indices) {
            if (lifetimeTokens >= STAGE_THRESHOLDS[i]) currentIdx = i
        }
        val nextTokens = if (currentIdx + 1 < STAGE_THRESHOLDS.size) STAGE_THRESHOLDS[currentIdx + 1] else null
        val currentFloor = if (currentIdx >= 0) STAGE_THRESHOLDS[currentIdx] else 0L
        val remaining = if (nextTokens != null) (nextTokens - lifetimeTokens).coerceAtLeast(0L) else 0L
        val fraction = if (nextTokens != null && nextTokens > currentFloor) {
            ((lifetimeTokens - currentFloor).toDouble() / (nextTokens - currentFloor).toDouble()).coerceIn(0.0, 1.0)
        } else {
            1.0
        }

        val stages = STAGE_THRESHOLDS.indices.map { i ->
            MascotStageView(
                stageNumber = i + 1,
                title = species.stageTitles[i],
                companionEmoji = species.stageEmojis[i],
                minTokens = STAGE_THRESHOLDS[i],
                perkText = STAGE_PERKS[i],
                isUnlocked = lifetimeTokens >= STAGE_THRESHOLDS[i],
                isCurrent = i == currentIdx
            )
        }

        val stageNumber = currentIdx + 1
        val stageTitle = if (currentIdx >= 0) species.stageTitles[currentIdx] else "Starter ${species.speciesName}"
        val companionEmoji = if (currentIdx >= 0) species.stageEmojis[currentIdx] else species.stageEmojis[0]
        val cheer = when (currentIdx) {
            -1 -> "Earn 50 tokens across worlds to evolve into ${species.stageTitles[0]}!"
            0 -> "Stage 1 unlocked! Keep earning tokens to evolve your ${species.stageTitles[0]}!"
            1 -> "Awesome! Your ${species.stageTitles[1]} is powering up fast!"
            2 -> "Whoa! ${species.stageTitles[2]} is glowing with earned tokens!"
            3 -> "Incredible! One more evolution to reach Mythic Legend!"
            else -> "Max Evolution! Your ${species.stageTitles[4]} is a true Clocky the Finder Legend!"
        }

        return DomainResult.Success(
            MascotProgressionView(
                avatarKey = species.avatarKey,
                speciesName = species.speciesName,
                stageNumber = stageNumber,
                totalStages = STAGE_THRESHOLDS.size,
                stageTitle = stageTitle,
                companionEmoji = companionEmoji,
                currentTokens = lifetimeTokens,
                nextStageTokens = nextTokens,
                tokensRemainingForNextStage = remaining,
                stageProgressFraction = fraction,
                cheerMessage = cheer,
                stages = stages
            )
        )
    }
}
