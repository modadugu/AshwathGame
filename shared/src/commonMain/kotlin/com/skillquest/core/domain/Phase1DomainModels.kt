package com.skillquest.core.domain

import kotlinx.serialization.Serializable

@Serializable
enum class MasteryStatus {
    NOT_STARTED,
    IN_PROGRESS,
    NEEDS_REVISION,
    ASSESSMENT_READY,
    MASTERED
}

@Serializable
enum class RewardAvailability {
    AVAILABLE,
    NOT_CONNECTED,
    INSUFFICIENT_TOKENS,
    EMERGENCY_LOCK
}

@Serializable
data class WorldView(
    val id: String,
    val slug: String,
    val name: String,
    val subjectId: String,
    val subjectSlug: String,
    val subjectName: String,
    val themeKey: String
)

@Serializable
data class WorldExplorerStatusView(
    val worldId: String,
    val worldSlug: String,
    val worldName: String,
    val completedForCurrentLevel: Boolean,
    val passedTodayCount: Int,
    val hasFreshDailyBonus: Boolean,
    val isSoftBraked: Boolean
)

@Serializable
data class GameCatalogItemView(
    val gameId: String,
    val slug: String,
    val title: String,
    val ageGroup: AgeGroup,
    val templateId: TemplateId,
    val templateVersion: Int,
    val worldId: String,
    val worldSlug: String,
    val worldName: String,
    val primarySkillId: String,
    val primarySkillName: String,
    val versionId: String,
    val versionNumber: Int,
    val difficulty: Difficulty,
    val durationMinutes: Int,
    val rewardTokens: Long,
    val effectiveRewardTokens: Long = rewardTokens,
    val dailyBonusTokens: Long = 0L,
    val isSoftBraked: Boolean = false,
    val rewardStatusNote: String? = null,
    val questionCount: Int,
    val questionBankSize: Int = questionCount,
    val minimumAccuracyPct: Double,
    val instructions: String
)

/**
 * Question view returned to the UI layer during an active game session.
 * Notice: `correctAnswer` is intentionally OMITTED so UI templates never hold or grade answers!
 */
@Serializable
data class GamePromptQuestionView(
    val position: Int,
    val questionId: String,
    val prompt: String,
    val options: List<String>,
    val answeredOption: String? = null,
    val wasCorrect: Boolean? = null
)

@Serializable
data class GameSessionView(
    val sessionId: String,
    val gameId: String,
    val gameTitle: String,
    val worldName: String,
    val templateId: TemplateId,
    val instructions: String,
    val rewardTokensOnPass: Long,
    val minimumAccuracyPct: Double,
    val questions: List<GamePromptQuestionView>
)

@Serializable
data class AnswerFeedbackView(
    val sessionId: String,
    val position: Int,
    val selectedOption: String,
    val isCorrect: Boolean,
    val explanation: String
)

@Serializable
data class QuestionHintView(
    val sessionId: String,
    val position: Int,
    val hintText: String,
    val eliminatedOption: String?,
    val hintsUsedForQuestion: Int
)

@Serializable
data class RevealedAnswerView(
    val sessionId: String,
    val position: Int,
    val correctAnswer: String,
    val explanation: String
)

@Serializable
data class GameCompletionResultView(
    val sessionId: String,
    val gameTitle: String,
    val totalQuestions: Int,
    val correctCount: Int,
    val incorrectCount: Int,
    val accuracyPct: Double,
    val durationSeconds: Long,
    val passed: Boolean,
    val xpAwarded: Long = 0L,
    val newGameLevel: Long,
    val newGameXp: Long = 0L,
    val tokensAwarded: Long,
    val dailyBonusTokens: Long = 0L,
    val wasSoftBraked: Boolean = false,
    val rewardBreakdownNote: String = "",
    val leveledUp: Boolean = false,
    val lifetimeEarnedTokens: Long = 0L,
    val newAvailableTokens: Long,
    val updatedSkillStatus: MasteryStatus,
    val newlyUnlockedAchievements: List<String>
)

@Serializable
data class GameHistoryItemView(
    val resultId: String,
    val sessionId: String,
    val gameTitle: String,
    val worldName: String,
    val accuracyPct: Double,
    val passed: Boolean,
    val xpAwarded: Long,
    val tokensAwarded: Long,
    val completedAt: String
)

@Serializable
data class SkillTreeNodeView(
    val skillId: String,
    val skillSlug: String,
    val skillName: String,
    val subjectName: String,
    val worldSlug: String,
    val worldName: String,
    val currentLevelNumber: Int,
    val currentLevelTitle: String,
    val totalAttempts: Long,
    val correctAnswers: Long,
    val incorrectAnswers: Long,
    val accuracyPct: Double,
    val distinctChallengeTypesCompleted: List<String>,
    val masteryScore: Double,
    val masteryStatus: MasteryStatus
)

@Serializable
data class LearningRecommendationView(
    val game: GameCatalogItemView,
    val reason: String,
    val priorityRank: Int
)

/**
 * Explicitly separates Token-Based Adventure Level (`gameLevel`, `lifetimeEarnedTokens`, `worldExplorerStatuses`)
 * from Academic Learning Progression (`skillNodes`, `skillsNeedingRevision`, `skillsAssessmentReady`)
 * per PRD §5.4.
 */
@Serializable
data class ChildProgressOverview(
    val childId: String,
    val gameLevel: Long,
    val gameXp: Long = 0L,
    val xpForNextGameLevel: Long = 0L,
    val lifetimeEarnedTokens: Long = 0L,
    val tokensPerLevel: Long = 50L,
    val tokensIntoCurrentLevel: Long = 0L,
    val tokensRemainingForNextLevel: Long = 50L,
    val requiredWorldsForNextLevel: Int = 3,
    val completedWorldsForNextLevel: Int = 0,
    val worldExplorerStatuses: List<WorldExplorerStatusView> = emptyList(),
    val levelUpBlockerNote: String? = null,
    val streakDays: Long = 0L,
    val totalGamesPassed: Long,
    val skillNodes: List<SkillTreeNodeView>,
    val skillsInProgressCount: Int,
    val skillsNeedingRevisionCount: Int,
    val skillsAssessmentReadyCount: Int,
    val skillsMasteredCount: Int,
    val nextUnlockableSkillName: String?
)

@Serializable
data class MissionItemView(
    val missionId: String,
    val slug: String,
    val title: String,
    val type: String,
    val periodKey: String,
    val progress: Int,
    val target: Int,
    val rewardTokens: Long,
    val status: String,
    val canClaim: Boolean
)

@Serializable
data class AchievementItemView(
    val achievementId: String,
    val slug: String,
    val title: String,
    val description: String,
    val category: String,
    val isUnlocked: Boolean,
    val earnedAt: String?
)

@Serializable
data class RewardStoreItemView(
    val rewardId: String,
    val priceTierId: String,
    val title: String,
    val rewardType: String,
    val durationMinutes: Long?,
    val tokenCost: Long,
    val availability: RewardAvailability,
    val availabilityNote: String
)

@Serializable
data class RedemptionItemView(
    val requestId: String,
    val childId: String,
    val childName: String?,
    val rewardTitle: String,
    val rewardType: String,
    val tokenCost: Long,
    val status: String,
    val rejectionReason: String?,
    val createdAt: String
)

@Serializable
data class ParentOverviewMetrics(
    val childrenCount: Int,
    val totalGamesPassed: Long,
    val totalSkillsTracked: Int,
    val totalSkillsMastered: Int,
    val totalTokensEarned: Long,
    val totalTokensRedeemed: Long,
    val totalTokensPending: Long,
    val pendingApprovalRequestsCount: Int,
    val enforcementStatus: EnforcementStatus,
    val hardwareVerified: Boolean
)

@Serializable
enum class CosmeticCategory {
    ACCESSORY,
    TITLE_BADGE,
    CARD_THEME
}

@Serializable
data class CosmeticShopItemView(
    val itemId: String,
    val category: CosmeticCategory,
    val title: String,
    val subtitle: String,
    val emoji: String,
    val tokenCost: Long,
    val isUnlocked: Boolean,
    val isEquipped: Boolean,
    val canAfford: Boolean
)

@Serializable
data class EquippedCosmeticsView(
    val accessoryId: String?,
    val accessoryEmoji: String?,
    val accessoryTitle: String?,
    val titleBadgeId: String?,
    val titleBadgeEmoji: String?,
    val titleBadgeLabel: String?,
    val cardThemeId: String?,
    val cardThemeTitle: String?
)

@Serializable
data class MascotStageView(
    val stageNumber: Int,
    val title: String,
    val companionEmoji: String,
    val minTokens: Long,
    val perkText: String,
    val isUnlocked: Boolean,
    val isCurrent: Boolean
)

@Serializable
data class MascotProgressionView(
    val avatarKey: String,
    val speciesName: String,
    val stageNumber: Int,
    val totalStages: Int,
    val stageTitle: String,
    val companionEmoji: String,
    val currentTokens: Long,
    val nextStageTokens: Long?,
    val tokensRemainingForNextStage: Long,
    val stageProgressFraction: Double,
    val cheerMessage: String,
    val stages: List<MascotStageView>
)

@Serializable
data class ChildLevelHorizonView(
    val childId: String,
    val childName: String,
    val ageGroup: AgeGroup,
    val currentLevel: Int,
    val highestInstalledLevel: Int,
    val nextTargetStartLevel: Int,
    val nextTargetEndLevel: Int,
    val availableChallengesCount: Int
)

@Serializable
data class ContentRefreshReportView(
    val repository: String,
    val branch: String,
    val githubReachable: Boolean,
    val githubPacksChecked: Int,
    val githubPacksInstalled: Int,
    val installedPackKeys: List<String>,
    val adaptiveLevelsAdded: List<Int>,
    val newChallengesAdded: Int,
    val totalChallengesNow: Int,
    val totalQuestionsNow: Int,
    val childHorizonSummaries: List<String>,
    val statusMessage: String
)
