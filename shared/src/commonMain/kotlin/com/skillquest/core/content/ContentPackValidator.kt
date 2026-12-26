package com.skillquest.core.content

import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.Difficulty
import com.skillquest.core.domain.PlatformCapsConfig
import com.skillquest.core.domain.TemplateId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ContentPackDto(
    val packKey: String,
    val version: Int,
    val schemaVersion: Int,
    val minAppVersion: String,
    val ageGroups: List<AgeGroup>,
    val subjects: List<SubjectSpecDto>,
    val worlds: List<WorldSpecDto>,
    val skills: List<SkillSpecDto>,
    val games: List<GameSpecDto>,
    val missions: List<MissionSpecDto> = emptyList(),
    val achievements: List<AchievementSpecDto> = emptyList(),
    val courses: List<CourseSpecDto> = emptyList()
)

@Serializable
data class CourseLessonSpecDto(
    val sortOrder: Int,
    val title: String,
    val contentType: String,
    val bodyText: String,
    val requiredPracticeAccuracy: Double = 70.0,
    val rewardTokens: Long = 10,
    val practiceQuestions: List<GameQuestionSpecDto>
)

@Serializable
data class CourseAssessmentSpecDto(
    val passingScore: Double = 80.0,
    val rewardTokens: Long = 20,
    val questions: List<GameQuestionSpecDto>
)

@Serializable
data class CourseSpecDto(
    val slug: String,
    val title: String,
    val description: String,
    val ageGroup: AgeGroup,
    val subjectSlug: String,
    val objectives: List<String>,
    val minAssessmentScore: Double = 80.0,
    val completionBonusTokens: Long = 15,
    val lessons: List<CourseLessonSpecDto>,
    val assessment: CourseAssessmentSpecDto
)

@Serializable
data class AchievementSpecDto(
    val slug: String,
    val title: String,
    val description: String,
    val category: String,
    val ruleType: String,
    val threshold: Int
)

@Serializable
data class SubjectSpecDto(
    val slug: String,
    val name: String,
    val sortOrder: Int
)

@Serializable
data class WorldSpecDto(
    val slug: String,
    val name: String,
    val subjectSlug: String,
    val themeKey: String
)

@Serializable
data class SkillLevelSpecDto(
    val levelNumber: Int,
    val title: String,
    val difficulty: Difficulty,
    val minAssessmentScore: Double,
    val requiredChallengeTypes: Int,
    val requiresRetentionPass: Boolean,
    val masteryRewardTokens: Long
)

@Serializable
data class SkillSpecDto(
    val slug: String,
    val subjectSlug: String,
    val worldSlug: String,
    val name: String,
    val ageGroup: AgeGroup,
    val prerequisiteSkillSlug: String? = null,
    val sortOrder: Int,
    val levels: List<SkillLevelSpecDto>
)

@Serializable
data class GameQuestionSpecDto(
    val id: String,
    val prompt: String,
    val options: List<String>,
    val correctAnswer: String,
    val explanation: String
)

@Serializable
data class GameSpecDto(
    val slug: String,
    val worldSlug: String,
    val primarySkillSlug: String,
    val title: String,
    val ageGroup: AgeGroup,
    val templateId: TemplateId,
    val templateVersion: Int,
    val versionNumber: Int,
    val difficulty: Difficulty,
    val durationMinutes: Int,
    val rewardTokens: Long,
    val minimumAccuracy: Double,
    val instructions: String,
    val questions: List<GameQuestionSpecDto>
)

@Serializable
data class MissionSpecDto(
    val slug: String,
    val title: String,
    val type: String,
    val ageGroup: AgeGroup,
    val targetCount: Int,
    val rewardTokens: Long
)

data class ContentValidationReport(
    val isValid: Boolean,
    val errors: List<String>,
    val pack: ContentPackDto?
)

/**
 * Server/CI/On-Device configuration-driven Content Pack Validator (PRD §10.4 & TEST_PLAN.md §2.6).
 * Verifies schema version, supported template versions, reward caps, referential integrity across
 * subjects/worlds/skills/games, and answer-key presence before any pack can be installed or activated.
 */
class ContentPackValidator(
    private val supportedSchemaVersion: Int = 1,
    private val supportedTemplateVersions: Map<TemplateId, Set<Int>> = mapOf(
        TemplateId.QUIZ_ADVENTURE to setOf(1),
        TemplateId.VISUAL_BUILDER to setOf(1),
        TemplateId.SPELLING_READING to setOf(1),
        TemplateId.LOGIC_PUZZLE to setOf(1)
    ),
    private val caps: PlatformCapsConfig = PlatformCapsConfig()
) {
    private val json = Json { ignoreUnknownKeys = false }

    fun validateJson(rawJson: String): ContentValidationReport {
        val dto = try {
            json.decodeFromString(ContentPackDto.serializer(), rawJson)
        } catch (e: Exception) {
            return ContentValidationReport(
                isValid = false,
                errors = listOf("JSON schema parse error: ${e.message}"),
                pack = null
            )
        }
        return validatePack(dto)
    }

    fun validatePack(pack: ContentPackDto): ContentValidationReport {
        val errors = mutableListOf<String>()

        if (pack.packKey.isBlank() || !pack.packKey.matches(Regex("^[a-z0-9-]+$"))) {
            errors += "Invalid packKey '${pack.packKey}' (must match ^[a-z0-9-]+$)"
        }
        if (pack.version < 1) {
            errors += "Pack version must be >= 1"
        }
        if (pack.schemaVersion != supportedSchemaVersion) {
            errors += "Unsupported schemaVersion=${pack.schemaVersion} (expected $supportedSchemaVersion)"
        }
        if (pack.ageGroups.isEmpty()) {
            errors += "ageGroups must not be empty"
        }

        val subjectSlugs = mutableSetOf<String>()
        for (s in pack.subjects) {
            if (!subjectSlugs.add(s.slug)) errors += "Duplicate subject slug '${s.slug}'"
        }
        if (subjectSlugs.isEmpty()) errors += "At least one subject is required"

        val worldSlugs = mutableSetOf<String>()
        for (w in pack.worlds) {
            if (!worldSlugs.add(w.slug)) errors += "Duplicate world slug '${w.slug}'"
            if (w.subjectSlug !in subjectSlugs) {
                errors += "World '${w.slug}' references unknown subject '${w.subjectSlug}'"
            }
        }
        if (worldSlugs.isEmpty()) errors += "At least one world is required"

        val skillSlugs = mutableSetOf<String>()
        for (sk in pack.skills) {
            if (!skillSlugs.add(sk.slug)) errors += "Duplicate skill slug '${sk.slug}'"
            if (sk.subjectSlug !in subjectSlugs) errors += "Skill '${sk.slug}' references unknown subject '${sk.subjectSlug}'"
            if (sk.worldSlug !in worldSlugs) errors += "Skill '${sk.slug}' references unknown world '${sk.worldSlug}'"
            if (sk.levels.isEmpty()) errors += "Skill '${sk.slug}' must define at least 1 level"
            for (lvl in sk.levels) {
                if (lvl.minAssessmentScore !in 50.0..100.0) {
                    errors += "Skill '${sk.slug}' level ${lvl.levelNumber} minAssessmentScore out of bounds"
                }
                if (lvl.masteryRewardTokens !in 1..caps.maxMissionRewardTokens) {
                    errors += "Skill '${sk.slug}' level ${lvl.levelNumber} masteryRewardTokens exceeds cap"
                }
            }
        }
        for (sk in pack.skills) {
            val prereq = sk.prerequisiteSkillSlug
            if (prereq != null && prereq !in skillSlugs) {
                errors += "Skill '${sk.slug}' prerequisite '$prereq' not found"
            }
        }

        val gameSlugs = mutableSetOf<String>()
        for (g in pack.games) {
            if (!gameSlugs.add(g.slug)) errors += "Duplicate game slug '${g.slug}'"
            if (g.worldSlug !in worldSlugs) errors += "Game '${g.slug}' references unknown world '${g.worldSlug}'"
            if (g.primarySkillSlug !in skillSlugs) errors += "Game '${g.slug}' references unknown skill '${g.primarySkillSlug}'"
            val allowedTplVersions = supportedTemplateVersions[g.templateId].orEmpty()
            if (g.templateVersion !in allowedTplVersions) {
                errors += "Game '${g.slug}' uses unsupported templateVersion=${g.templateVersion} for ${g.templateId}"
            }
            if (g.rewardTokens !in 1..caps.maxGameRewardTokens) {
                errors += "Game '${g.slug}' rewardTokens=${g.rewardTokens} exceeds platform cap (${caps.maxGameRewardTokens})"
            }
            if (g.minimumAccuracy !in 50.0..100.0) {
                errors += "Game '${g.slug}' minimumAccuracy=${g.minimumAccuracy} must be between 50 and 100"
            }
            if (g.questions.isEmpty()) {
                errors += "Game '${g.slug}' must contain at least 1 question"
            }
            for (q in g.questions) {
                if (q.prompt.isBlank()) errors += "Game '${g.slug}' question '${q.id}' has blank prompt"
                if (q.options.size < 2) errors += "Game '${g.slug}' question '${q.id}' must have >= 2 options"
                if (q.correctAnswer.isBlank() || q.correctAnswer !in q.options) {
                    errors += "Game '${g.slug}' question '${q.id}' correctAnswer '${q.correctAnswer}' must exist in options"
                }
            }
        }

        for (m in pack.missions) {
            if (m.rewardTokens !in 1..caps.maxMissionRewardTokens) {
                errors += "Mission '${m.slug}' rewardTokens=${m.rewardTokens} exceeds platform cap (${caps.maxMissionRewardTokens})"
            }
        }

        val achievementSlugs = mutableSetOf<String>()
        val validRules = setOf("GAMES_PASSED", "PERFECT_ACCURACY", "DISTINCT_WORLDS", "TOKENS_EARNED", "STREAK_DAYS")
        for (a in pack.achievements) {
            if (!achievementSlugs.add(a.slug)) errors += "Duplicate achievement slug '${a.slug}'"
            if (a.ruleType !in validRules) errors += "Achievement '${a.slug}' has invalid ruleType '${a.ruleType}'"
            if (a.threshold < 1) errors += "Achievement '${a.slug}' threshold must be >= 1"
        }

        val courseSlugs = mutableSetOf<String>()
        for (c in pack.courses) {
            if (!courseSlugs.add(c.slug)) errors += "Duplicate course slug '${c.slug}'"
            if (c.subjectSlug !in subjectSlugs) errors += "Course '${c.slug}' references unknown subject '${c.subjectSlug}'"
            if (c.lessons.isEmpty()) errors += "Course '${c.slug}' must have at least 1 lesson"
            if (c.completionBonusTokens !in 0..caps.maxMissionRewardTokens) {
                errors += "Course '${c.slug}' completionBonusTokens exceeds cap"
            }
            for (l in c.lessons) {
                if (l.practiceQuestions.isEmpty()) errors += "Lesson '${l.title}' in '${c.slug}' requires practiceQuestions"
                if (l.rewardTokens !in 0..caps.maxGameRewardTokens) errors += "Lesson '${l.title}' rewardTokens exceeds cap"
                l.practiceQuestions.forEach { q ->
                    if (q.correctAnswer !in q.options) errors += "Lesson '${l.title}' question '${q.id}' invalid correctAnswer"
                }
            }
            if (c.assessment.questions.isEmpty()) errors += "Course '${c.slug}' assessment requires questions"
            c.assessment.questions.forEach { q ->
                if (q.correctAnswer !in q.options) errors += "Course '${c.slug}' assessment question '${q.id}' invalid correctAnswer"
            }
        }

        return ContentValidationReport(
            isValid = errors.isEmpty(),
            errors = errors,
            pack = if (errors.isEmpty()) pack else null
        )
    }
}
