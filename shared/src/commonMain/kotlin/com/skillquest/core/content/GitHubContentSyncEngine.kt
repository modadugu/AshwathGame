package com.skillquest.core.content

import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.ChildLevelHorizonView
import com.skillquest.core.domain.ContentRefreshReportView
import com.skillquest.core.domain.Difficulty
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.ParentContext
import com.skillquest.core.domain.TemplateId
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.ports.RemoteHttpClientPort
import com.skillquest.db.SkillQuestDatabase
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
data class GitHubManifestPackEntryDto(
    val packKey: String,
    val version: Int = 1,
    val minLevel: Int = 1,
    val maxLevel: Int = 3,
    val title: String = "",
    val path: String,
    val ageGroups: List<AgeGroup> = emptyList()
)

@Serializable
data class GitHubContentManifestDto(
    val schemaVersion: Int = 1,
    val repository: String = GitHubContentSyncEngine.DEFAULT_REPOSITORY,
    val branch: String = GitHubContentSyncEngine.DEFAULT_BRANCH,
    val packs: List<GitHubManifestPackEntryDto> = emptyList()
)

/**
 * Parent-triggered GitHub Content Sync & Adaptive Next-Levels Engine.
 *
 * When a parent clicks "Refresh Levels & Challenges":
 * 1. Computes each child's current standing level (`gameLevel` / highest skill level reached)
 *    and target horizon = next 3-4 levels (`currentLevel + 1 .. currentLevel + levelsAhead`).
 * 2. Fetches `content/manifest.json` from this project's GitHub repository and installs all
 *    validated content packs covering up to the family's target level horizon (plus any updated
 *    starter pack on GitHub).
 * 3. Automatically ensures the next 3-4 levels ahead of every child exist across all 4 worlds
 *    (even if a child has progressed beyond the highest static pack currently pushed to GitHub),
 *    generating and installing validated 12-question level-calibrated packs into SQLite.
 */
class GitHubContentSyncEngine(
    private val db: SkillQuestDatabase,
    private val installer: ContentPackInstaller,
    private val remoteHttp: RemoteHttpClientPort,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    companion object {
        const val DEFAULT_REPOSITORY = "modadugu/AshwathGame"
        const val DEFAULT_BRANCH = "main"
        const val DEFAULT_LEVELS_AHEAD = 4

        private val SUBJECTS = listOf(
            SubjectSpecDto("mathematics", "Mathematics", 1),
            SubjectSpecDto("language-arts", "Reading & Language", 2),
            SubjectSpecDto("science", "Science & Discovery", 3),
            SubjectSpecDto("logic-coding", "Logic & Coding", 4),
            SubjectSpecDto("brain-teasers", "Brain Teasers", 5)
        )

        private val WORLDS = listOf(
            WorldSpecDto("math-kingdom", "Math Kingdom", "mathematics", "royal-gold"),
            WorldSpecDto("word-explorer", "Word Explorer", "language-arts", "forest-emerald"),
            WorldSpecDto("science-galaxy", "Science Galaxy", "science", "cosmic-blue"),
            WorldSpecDto("logic-universe", "Logic Universe", "logic-coding", "cyber-violet"),
            WorldSpecDto("brain-teaser-arena", "Brain Teasers", "brain-teasers", "electric-amber")
        )

        private data class SkillSlot(
            val slug: String,
            val name: String,
            val ageGroup: AgeGroup,
            val subjectSlug: String,
            val worldSlug: String,
            val templateId: TemplateId,
            val sortOrder: Int
        )

        private val SKILL_SLOTS = listOf(
            // Math Kingdom (5 age groups: 4-5, 6-7, 8-9, 10-11, 12-13)
            SkillSlot("counting-foundations", "Counting & Number Sense", AgeGroup.EXPLORER_4_6, "mathematics", "math-kingdom", TemplateId.QUIZ_ADVENTURE, 1),
            SkillSlot("addition-subtraction-fluency", "Addition, Subtraction & Place Value", AgeGroup.BUILDER_6_7, "mathematics", "math-kingdom", TemplateId.QUIZ_ADVENTURE, 2),
            SkillSlot("multiplication", "Multiplication Mastery", AgeGroup.ADVENTURER_7_9, "mathematics", "math-kingdom", TemplateId.QUIZ_ADVENTURE, 3),
            SkillSlot("decimals-prealgebra", "Decimals, Fractions & Pre-Algebra", AgeGroup.PIONEER_10_11, "mathematics", "math-kingdom", TemplateId.QUIZ_ADVENTURE, 4),
            SkillSlot("fractions-ratios", "Algebra, Ratios & Proportions", AgeGroup.CHAMPION_10_13, "mathematics", "math-kingdom", TemplateId.QUIZ_ADVENTURE, 5),

            // Word Explorer
            SkillSlot("phonics-alphabet", "Alphabet & Phonics", AgeGroup.EXPLORER_4_6, "language-arts", "word-explorer", TemplateId.SPELLING_READING, 6),
            SkillSlot("sight-words-sentences", "Sight Words & Sentence Craft", AgeGroup.BUILDER_6_7, "language-arts", "word-explorer", TemplateId.SPELLING_READING, 7),
            SkillSlot("spelling-patterns", "Spelling & Word Patterns", AgeGroup.ADVENTURER_7_9, "language-arts", "word-explorer", TemplateId.SPELLING_READING, 8),
            SkillSlot("vocabulary-roots", "Vocabulary, Roots & Context Clues", AgeGroup.PIONEER_10_11, "language-arts", "word-explorer", TemplateId.SPELLING_READING, 9),
            SkillSlot("reading-inference", "Reading Comprehension & Inference", AgeGroup.CHAMPION_10_13, "language-arts", "word-explorer", TemplateId.SPELLING_READING, 10),

            // Science Galaxy
            SkillSlot("living-nature", "Animals, Plants & Seasons", AgeGroup.EXPLORER_4_6, "science", "science-galaxy", TemplateId.VISUAL_BUILDER, 11),
            SkillSlot("earth-weather-habitats", "Habitats, Weather & Matter", AgeGroup.BUILDER_6_7, "science", "science-galaxy", TemplateId.VISUAL_BUILDER, 12),
            SkillSlot("solar-system", "Solar System & Planets", AgeGroup.ADVENTURER_7_9, "science", "science-galaxy", TemplateId.VISUAL_BUILDER, 13),
            SkillSlot("energy-ecosystems", "Forces, Energy & Ecosystems", AgeGroup.PIONEER_10_11, "science", "science-galaxy", TemplateId.VISUAL_BUILDER, 14),
            SkillSlot("human-biology", "Human Body & Cell Science", AgeGroup.CHAMPION_10_13, "science", "science-galaxy", TemplateId.VISUAL_BUILDER, 15),

            // Logic Universe
            SkillSlot("visual-memory", "Memory & Shape Matching", AgeGroup.EXPLORER_4_6, "logic-coding", "logic-universe", TemplateId.LOGIC_PUZZLE, 16),
            SkillSlot("pattern-sorting-logic", "Pattern Sorting & Rule Puzzles", AgeGroup.BUILDER_6_7, "logic-coding", "logic-universe", TemplateId.LOGIC_PUZZLE, 17),
            SkillSlot("sequence-recognition", "Pattern & Sequence Logic", AgeGroup.ADVENTURER_7_9, "logic-coding", "logic-universe", TemplateId.LOGIC_PUZZLE, 18),
            SkillSlot("deductive-coding-logic", "Deductive Puzzles & Flow Logic", AgeGroup.PIONEER_10_11, "logic-coding", "logic-universe", TemplateId.LOGIC_PUZZLE, 19),
            SkillSlot("pattern-algorithms", "Algorithms & Cipher Logic", AgeGroup.CHAMPION_10_13, "logic-coding", "logic-universe", TemplateId.LOGIC_PUZZLE, 20),

            // Brain Teasers (NEW 5th World!)
            SkillSlot("mini-riddles-4-5", "Fun Riddles & Picture Tricks", AgeGroup.EXPLORER_4_6, "brain-teasers", "brain-teaser-arena", TemplateId.QUIZ_ADVENTURE, 21),
            SkillSlot("clever-clues-6-7", "Clever Riddles & Think-Fast Clues", AgeGroup.BUILDER_6_7, "brain-teasers", "brain-teaser-arena", TemplateId.QUIZ_ADVENTURE, 22),
            SkillSlot("lateral-puzzles-8-9", "Lateral Thinking & Number Tricks", AgeGroup.ADVENTURER_7_9, "brain-teasers", "brain-teaser-arena", TemplateId.QUIZ_ADVENTURE, 23),
            SkillSlot("mystery-paradoxes-10-11", "Brain Benders & Mystery Clues", AgeGroup.PIONEER_10_11, "brain-teasers", "brain-teaser-arena", TemplateId.QUIZ_ADVENTURE, 24),
            SkillSlot("grand-enigma-12-13", "Grand Enigmas & Paradoxes", AgeGroup.CHAMPION_10_13, "brain-teasers", "brain-teaser-arena", TemplateId.QUIZ_ADVENTURE, 25)
        )
    }

    fun getChildrenLevelHorizons(
        familyId: String,
        levelsAhead: Int = DEFAULT_LEVELS_AHEAD
    ): List<ChildLevelHorizonView> {
        val safeAhead = levelsAhead.coerceIn(1, 6)
        val children = db.skillQuestQueries.selectActiveChildrenByFamily(familyId).executeAsList()
        val activeGames = db.skillQuestQueries.selectActiveGamesCatalog().executeAsList()

        return children.map { child ->
            val age = AgeGroup.valueOf(child.age_group)
            val ageGames = activeGames.filter { it.game_age_group == age.name }
            val standingLevel = child.game_level.toInt().coerceAtLeast(1)
            val highestInstalled = highestInstalledLevelForAge(age, ageGames.map { it.game_slug })
            ChildLevelHorizonView(
                childId = child.id,
                childName = child.display_name,
                ageGroup = age,
                currentLevel = standingLevel,
                highestInstalledLevel = highestInstalled,
                nextTargetStartLevel = standingLevel + 1,
                nextTargetEndLevel = standingLevel + safeAhead,
                availableChallengesCount = ageGames.size
            )
        }
    }

    suspend fun refreshFromGitHubAndExpandLevels(
        parentContext: ParentContext,
        repository: String = DEFAULT_REPOSITORY,
        branch: String = DEFAULT_BRANCH,
        levelsAhead: Int = DEFAULT_LEVELS_AHEAD
    ): DomainResult<ContentRefreshReportView> {
        val now = clock.nowUtc()
        if (parentContext.isExpired(now)) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }

        val cleanRepo = repository.trim().removePrefix("https://github.com/").removeSuffix(".git").trim('/')
        if (cleanRepo.isBlank() || !cleanRepo.contains("/")) {
            return DomainResult.Failure(DomainError.Validation("repository", "Repository must be in 'owner/repo' format"))
        }
        val cleanBranch = branch.trim().ifBlank { DEFAULT_BRANCH }
        val safeAhead = levelsAhead.coerceIn(3, 6)

        val gamesBefore = db.skillQuestQueries.selectActiveGamesCatalog().executeAsList().map { it.game_slug }.toSet()
        val horizonsBefore = getChildrenLevelHorizons(parentContext.familyId, safeAhead)
        val maxTargetLevel = horizonsBefore.maxOfOrNull { it.nextTargetEndLevel } ?: (1 + safeAhead)

        var githubReachable = false
        var githubPacksChecked = 0
        var githubPacksInstalled = 0
        val installedPackKeys = mutableListOf<String>()
        var githubErrorNote: String? = null

        val rawBase = "https://raw.githubusercontent.com/$cleanRepo/$cleanBranch"

        if (remoteHttp.isEnabled) {
            val manifestUrl = "$rawBase/content/manifest.json"
            when (val manifestRes = remoteHttp.getJson(manifestUrl)) {
                is DomainResult.Success -> {
                    githubReachable = true
                    val manifest = runCatching {
                        json.decodeFromString(GitHubContentManifestDto.serializer(), manifestRes.value)
                    }.getOrNull()

                    if (manifest != null) {
                        val candidatePacks = manifest.packs
                            .filter { it.minLevel <= maxTargetLevel }
                            .sortedBy { it.minLevel }
                        for (entry in candidatePacks) {
                            githubPacksChecked++
                            val packUrl = "$rawBase/${entry.path.trimStart('/')}"
                            val packRes = remoteHttp.getJson(packUrl)
                            if (packRes is DomainResult.Success) {
                                val installRes = installer.installPackJson(packRes.value, source = "REMOTE")
                                if (installRes is DomainResult.Success) {
                                    githubPacksInstalled++
                                    installedPackKeys += "${installRes.value.packKey}@v${installRes.value.version}"
                                }
                            }
                        }
                    } else {
                        githubErrorNote = "Manifest JSON format could not be parsed."
                    }
                }
                is DomainResult.Failure -> {
                    // Fallback: check starter-v1/pack.json directly if manifest.json isn't pushed to GitHub yet
                    val fallbackUrl = "$rawBase/content/packs/starter-v1/pack.json"
                    when (val starterRes = remoteHttp.getJson(fallbackUrl)) {
                        is DomainResult.Success -> {
                            githubReachable = true
                            githubPacksChecked++
                            val installRes = installer.installPackJson(starterRes.value, source = "REMOTE")
                            if (installRes is DomainResult.Success) {
                                githubPacksInstalled++
                                installedPackKeys += "${installRes.value.packKey}@v${installRes.value.version}"
                            }
                        }
                        is DomainResult.Failure -> {
                            githubErrorNote = manifestRes.error.message
                        }
                    }
                }
            }
        } else {
            githubErrorNote = "Remote HTTP client is disabled on this runtime."
        }

        // Guarantee next 3-4 levels ahead of EVERY child's current standing exist across all 4 worlds!
        val activeSlugsAfterGitHub = db.skillQuestQueries.selectActiveGamesCatalog()
            .executeAsList()
            .map { it.game_slug }
            .toMutableSet()

        val adaptiveLevelsAdded = linkedSetOf<Int>()
        val targetsByAge = if (horizonsBefore.isEmpty()) {
            mapOf(AgeGroup.ADVENTURER_7_9 to (4..(3 + safeAhead)).toList())
        } else {
            horizonsBefore.groupBy { it.ageGroup }.mapValues { (_, list) ->
                val minStart = list.minOf { it.nextTargetStartLevel }.coerceAtLeast(4)
                val maxEnd = list.maxOf { it.nextTargetEndLevel }.coerceAtLeast(minStart)
                (minStart..maxEnd).toList()
            }
        }

        for ((ageGroup, targetLevels) in targetsByAge) {
            val ageTag = ageGroup.name.substringBefore("_").lowercase()
            val missingLevels = targetLevels.filter { lv ->
                !hasLevelChallenges(ageTag, lv, activeSlugsAfterGitHub)
            }
            if (missingLevels.isNotEmpty()) {
                val adaptivePack = buildAdaptiveLevelsPack(ageGroup, missingLevels)
                val rawPackJson = json.encodeToString(adaptivePack)
                val installRes = installer.installPackJson(
                    rawJson = rawPackJson,
                    source = if (githubReachable) "REMOTE" else "BUNDLED"
                )
                if (installRes is DomainResult.Success) {
                    adaptiveLevelsAdded.addAll(missingLevels)
                    installedPackKeys += "${adaptivePack.packKey}@v${adaptivePack.version}"
                    adaptivePack.games.forEach { activeSlugsAfterGitHub.add(it.slug) }
                }
            }
        }

        val allGamesAfter = db.skillQuestQueries.selectActiveGamesCatalog().executeAsList()
        val newChallengesAdded = (allGamesAfter.map { it.game_slug }.toSet() - gamesBefore).size
        val totalQuestionsNow = allGamesAfter.sumOf { it.question_count.toInt() }
        val horizonsAfter = getChildrenLevelHorizons(parentContext.familyId, safeAhead)

        val summaries = horizonsAfter.map { h ->
            "${h.childName} (Lv.${h.currentLevel}) → Levels up to Lv.${h.highestInstalledLevel} ready (${h.availableChallengesCount} challenges)"
        }

        val statusMsg = buildString {
            if (githubReachable) {
                append("Synced with GitHub ($cleanRepo@$cleanBranch): $githubPacksInstalled/$githubPacksChecked pack(s) active")
            } else {
                append("GitHub offline/unreachable (${githubErrorNote ?: "network unavailable"}) — expanded locally")
            }
            if (newChallengesAdded > 0) {
                append(", added $newChallengesAdded new challenges")
            }
            if (adaptiveLevelsAdded.isNotEmpty()) {
                append(" (auto-generated Levels ${adaptiveLevelsAdded.sorted().joinToString(", ")})")
            }
            append(". Total: ${allGamesAfter.size} challenges, $totalQuestionsNow questions.")
        }

        db.skillQuestQueries.insertAuditLog(
            id = ids.newUuid(),
            familyId = parentContext.familyId,
            actor = "PARENT:${parentContext.parentId}",
            action = "CONTENT_REFRESH_GITHUB",
            resourceType = "CONTENT_PACK",
            resourceId = "$cleanRepo@$cleanBranch",
            beforeJson = """{"challengesBefore":${gamesBefore.size}}""",
            afterJson = """{"githubReachable":$githubReachable,"githubPacksInstalled":$githubPacksInstalled,"newChallengesAdded":$newChallengesAdded,"totalChallengesNow":${allGamesAfter.size}}""",
            createdAt = now.toString()
        )

        return DomainResult.Success(
            ContentRefreshReportView(
                repository = cleanRepo,
                branch = cleanBranch,
                githubReachable = githubReachable,
                githubPacksChecked = githubPacksChecked,
                githubPacksInstalled = githubPacksInstalled,
                installedPackKeys = installedPackKeys.distinct(),
                adaptiveLevelsAdded = adaptiveLevelsAdded.sorted(),
                newChallengesAdded = newChallengesAdded,
                totalChallengesNow = allGamesAfter.size,
                totalQuestionsNow = totalQuestionsNow,
                childHorizonSummaries = summaries,
                statusMessage = statusMsg
            )
        )
    }

    private fun highestInstalledLevelForAge(ageGroup: AgeGroup, gameSlugs: List<String>): Int {
        var maxLv = 3 // starter-v1 covers Levels 1-3 (Easy, Medium, Hard)
        val regex = Regex("-lv(\\d+)-")
        for (slug in gameSlugs) {
            val m = regex.find(slug) ?: continue
            val lv = m.groupValues[1].toIntOrNull() ?: continue
            if (lv > maxLv) maxLv = lv
        }
        return maxLv
    }

    private fun hasLevelChallenges(ageTag: String, levelNumber: Int, existingSlugs: Set<String>): Boolean {
        val marker = "-lv$levelNumber-$ageTag"
        return existingSlugs.count { it.contains(marker) } >= 5
    }

    private fun buildAdaptiveLevelsPack(ageGroup: AgeGroup, levels: List<Int>): ContentPackDto {
        val ageTag = ageGroup.name.substringBefore("_").lowercase()
        val minLv = levels.min()
        val maxLv = levels.max()
        val slots = SKILL_SLOTS.filter { it.ageGroup == ageGroup }

        val skills = slots.map { slot ->
            SkillSpecDto(
                slug = slot.slug,
                subjectSlug = slot.subjectSlug,
                worldSlug = slot.worldSlug,
                name = slot.name,
                ageGroup = slot.ageGroup,
                sortOrder = slot.sortOrder,
                levels = levels.map { lv ->
                    SkillLevelSpecDto(
                        levelNumber = lv,
                        title = "Level $lv Mastery",
                        difficulty = if (lv <= 4) Difficulty.MEDIUM else Difficulty.HARD,
                        minAssessmentScore = 80.0,
                        requiredChallengeTypes = 2,
                        requiresRetentionPass = true,
                        masteryRewardTokens = (20L + lv * 2L).coerceAtMost(80L)
                    )
                }
            )
        }

        val worldLabels = mapOf(
            "math-kingdom" to "Math Quest",
            "word-explorer" to "Word Quest",
            "science-galaxy" to "Science Mission",
            "logic-universe" to "Logic Circuit",
            "brain-teaser-arena" to "Brain Teasers"
        )

        val games = mutableListOf<GameSpecDto>()
        for (slot in slots) {
            for (lv in levels) {
                val rng = Random(lv * 997 + slot.sortOrder * 37 + ageGroup.ordinal * 13)
                val diff = if (lv <= 4) Difficulty.MEDIUM else Difficulty.HARD
                val reward = if (diff == Difficulty.MEDIUM) 5L else if (lv <= 7) 8L else 10L
                val slug = "${slot.worldSlug}-lv$lv-$ageTag"
                val prefix = "adp_lv${lv}_${ageTag}_${slot.worldSlug.substringBefore("-")}"
                val questions = generateLevelQuestions(slot.worldSlug, ageGroup, lv, prefix, rng)

                games += GameSpecDto(
                    slug = slug,
                    worldSlug = slot.worldSlug,
                    primarySkillSlug = slot.slug,
                    title = "Level $lv ${worldLabels[slot.worldSlug] ?: "Quest"}",
                    ageGroup = ageGroup,
                    templateId = slot.templateId,
                    templateVersion = 1,
                    versionNumber = 1,
                    difficulty = diff,
                    durationMinutes = 4,
                    rewardTokens = reward,
                    minimumAccuracy = 75.0,
                    instructions = "Level $lv adaptive progression quest in ${slot.name}! Solve the challenge to advance.",
                    questions = questions
                )
            }
        }

        return ContentPackDto(
            packKey = "adaptive-$ageTag-lv$minLv-lv$maxLv",
            version = 1,
            schemaVersion = 1,
            minAppVersion = "0.1.0",
            ageGroups = listOf(ageGroup),
            subjects = SUBJECTS,
            worlds = WORLDS,
            skills = skills,
            games = games
        )
    }

    private fun generateLevelQuestions(
        worldSlug: String,
        ageGroup: AgeGroup,
        level: Int,
        prefix: String,
        rng: Random
    ): List<GameQuestionSpecDto> = when (worldSlug) {
        "math-kingdom" -> generateMathQuestions(ageGroup, level, prefix, rng)
        "logic-universe" -> generateLogicQuestions(ageGroup, level, prefix, rng)
        "word-explorer" -> generateWordQuestions(ageGroup, level, prefix, rng)
        "brain-teaser-arena" -> generateBrainTeaserQuestions(ageGroup, level, prefix, rng)
        else -> generateScienceQuestions(ageGroup, level, prefix, rng)
    }

    private fun uniqueOptions(correct: String, candidates: List<String>, rng: Random): List<String> {
        val opts = mutableListOf(correct)
        for (c in candidates) {
            if (c.isNotBlank() && c !in opts) opts += c
            if (opts.size == 4) break
        }
        var bump = 1
        while (opts.size < 4) {
            val asInt = correct.toIntOrNull()
            val cand = if (asInt != null) "${asInt + bump}" else "$correct ($bump)"
            if (cand !in opts) opts += cand
            bump++
        }
        return opts.shuffled(rng)
    }

    private fun generateMathQuestions(age: AgeGroup, lv: Int, prefix: String, rng: Random): List<GameQuestionSpecDto> {
        return (1..12).map { i ->
            val (prompt, ans, expl) = when (age) {
                AgeGroup.EXPLORER_4_6, AgeGroup.BUILDER_6_7 -> {
                    val bump = if (age == AgeGroup.BUILDER_6_7) 6 else 0
                    val a = rng.nextInt(3 + lv + bump, 8 + lv * 2 + bump)
                    val b = rng.nextInt(2, 5 + lv + bump / 2)
                    if (i % 2 == 0) {
                        val s = a + b
                        Triple("Lv.$lv Math: What is $a + $b?", s, "Adding $a and $b gives $s.")
                    } else {
                        val big = a + b
                        Triple("Lv.$lv Math: What is $big - $b?", a, "$big minus $b equals $a.")
                    }
                }
                AgeGroup.ADVENTURER_7_9 -> {
                    when (i % 3) {
                        0 -> {
                            val a = rng.nextInt(4 + lv / 2, 10 + lv)
                            val b = rng.nextInt(3, 8 + lv / 2)
                            val c = rng.nextInt(3, 12 + lv)
                            val s = a * b + c
                            Triple("Lv.$lv Multi-Step: Compute ($a x $b) + $c.", s, "$a x $b = ${a * b}; plus $c = $s.")
                        }
                        1 -> {
                            val d = rng.nextInt(3, 8 + lv / 2)
                            val q = rng.nextInt(4 + lv / 2, 11 + lv)
                            val total = d * q
                            Triple("Lv.$lv Division: Split $total coins equally into $d chests. How many each?", q, "$total / $d = $q.")
                        }
                        else -> {
                            val w = rng.nextInt(4 + lv, 12 + lv)
                            val h = rng.nextInt(3 + lv / 2, 9 + lv)
                            val p = 2 * (w + h)
                            Triple("Lv.$lv Perimeter: A rectangle is $w by $h units. Perimeter?", p, "2 x ($w + $h) = $p.")
                        }
                    }
                }
                AgeGroup.PIONEER_10_11, AgeGroup.CHAMPION_10_13 -> {
                    val boost = if (age == AgeGroup.CHAMPION_10_13) 2 else 0
                    when (i % 3) {
                        0 -> {
                            val m = rng.nextInt(3 + boost, 6 + lv / 2 + boost)
                            val x = rng.nextInt(3 + lv / 2, 10 + lv)
                            val c = rng.nextInt(4, 15 + lv)
                            val rhs = m * x + c
                            Triple("Lv.$lv Algebra: Solve for x in ${m}x + $c = $rhs.", x, "${m}x = ${rhs - c}, so x = $x.")
                        }
                        1 -> {
                            val pct = listOf(15, 20, 25, 30, 40, 50)[rng.nextInt(6)]
                            val base = rng.nextInt(4 + lv, 10 + lv) * 20
                            val res = (base * pct) / 100
                            Triple("Lv.$lv Percent: What is $pct% of $base?", res, "($pct / 100) x $base = $res.")
                        }
                        else -> {
                            val a = rng.nextInt(3 + lv / 2 + boost, 8 + lv / 2 + boost)
                            val b = rng.nextInt(2, 6 + lv / 2)
                            val res = a * a + b * 2
                            Triple("Lv.$lv Powers: Evaluate $a^2 + 2 x $b.", res, "$a^2 = ${a * a}; plus ${b * 2} = $res.")
                        }
                    }
                }
            }
            val opts = uniqueOptions("$ans", listOf("${ans + 2}", "${(ans - 2).coerceAtLeast(0)}", "${ans + 5}", "${ans + 1}"), rng)
            GameQuestionSpecDto("${prefix}_q$i", prompt, opts, "$ans", expl)
        }
    }

    private fun generateLogicQuestions(age: AgeGroup, lv: Int, prefix: String, rng: Random): List<GameQuestionSpecDto> {
        return (1..12).map { i ->
            val (prompt, ans, expl) = when (age) {
                AgeGroup.EXPLORER_4_6, AgeGroup.BUILDER_6_7 -> {
                    val step = listOf(2, 3, 4, 5)[rng.nextInt(4)]
                    val s = rng.nextInt(1, 6 + lv)
                    val a = s + step * 4
                    Triple("Lv.$lv Pattern: $s, ${s + step}, ${s + step * 2}, ${s + step * 3}, ?", a, "Add +$step each time -> $a.")
                }
                AgeGroup.ADVENTURER_7_9 -> {
                    if (i % 2 == 0) {
                        val n = rng.nextInt(3, 8 + lv)
                        val add = rng.nextInt(2, 6 + lv / 2)
                        val a = n * 2 + add
                        Triple("Lv.$lv Code Rule: Rule(n) = 2*n + $add. Find Rule($n).", a, "2 x $n + $add = $a.")
                    } else {
                        val s = rng.nextInt(2, 6 + lv / 2)
                        val d = rng.nextInt(2, 5 + lv / 2)
                        val t2 = s + d
                        val t3 = t2 + d + 1
                        val t4 = t3 + d + 2
                        val a = t4 + d + 3
                        Triple("Lv.$lv Growing Pattern: $s, $t2, $t3, $t4, ?", a, "Differences increase by +1 each step -> $a.")
                    }
                }
                AgeGroup.PIONEER_10_11, AgeGroup.CHAMPION_10_13 -> {
                    if (i % 2 == 0) {
                        val start = rng.nextInt(2, 6 + lv / 2)
                        val step = rng.nextInt(3, 6 + lv / 2)
                        val loops = rng.nextInt(3, 6)
                        val a = start + step * loops
                        Triple("Lv.$lv Algorithm Trace: x=$start; loop $loops times: x = x + $step. Final x?", a, "$start + $loops x $step = $a.")
                    } else {
                        val a0 = rng.nextInt(2, 5)
                        val a1 = rng.nextInt(3, 6 + lv / 2)
                        val a2 = a0 + a1
                        val a3 = a1 + a2
                        val ansVal = a2 + a3
                        Triple("Lv.$lv Sequence: $a0, $a1, $a2, $a3, ?", ansVal, "Sum of previous two terms: $a2 + $a3 = $ansVal.")
                    }
                }
            }
            val opts = uniqueOptions("$ans", listOf("${ans + 1}", "${(ans - 1).coerceAtLeast(0)}", "${ans + 3}", "${ans + 4}"), rng)
            GameQuestionSpecDto("${prefix}_q$i", prompt, opts, "$ans", expl)
        }
    }

    private fun generateWordQuestions(age: AgeGroup, lv: Int, prefix: String, rng: Random): List<GameQuestionSpecDto> {
        val bank = listOf(
            Triple("Which word is a synonym for 'BRAVE'?", "Courageous", listOf("Timid", "Sleepy", "Fragile")),
            Triple("What does the prefix 'RE-' mean in 'REBUILD'?", "Again", listOf("Never", "Under", "Without")),
            Triple("Choose the antonym of 'EXPAND'.", "Shrink", listOf("Grow", "Stretch", "Multiply")),
            Triple("Which word means 'looking carefully at details'?", "Observant", listOf("Forgetful", "Noisy", "Clumsy")),
            Triple("Pick the correctly spelled word.", "ENVIRONMENT", listOf("ENVIROMENT", "ENVYRONMENT", "ENVIRONMANT")),
            Triple("Which prefix means 'before'?", "PRE-", listOf("POST-", "ANTI-", "SUB-")),
            Triple("What is the plural of 'GALAXY'?", "GALAXIES", listOf("GALAXYS", "GALAXES", "GALAXYIES")),
            Triple("Choose the best synonym for 'CURIOUS'.", "Inquisitive", listOf("Bored", "Silent", "Ordinary")),
            Triple("Which word describes a comparison using 'like' or 'as'?", "Simile", listOf("Verb", "Prefix", "Plural")),
            Triple("What does the root 'BIO' mean in 'biology'?", "Life", listOf("Water", "Light", "Sound")),
            Triple("Choose the correctly spelled word.", "KNOWLEDGE", listOf("NOWLEDGE", "KNOWLEGE", "KNOLEDGE")),
            Triple("Pick the strong verb that shows fast motion.", "Sprinted", listOf("Sat", "Waited", "Rested"))
        )
        return bank.mapIndexed { idx, (q, ans, dist) ->
            val opts = uniqueOptions(ans, dist, rng)
            GameQuestionSpecDto("${prefix}_q${idx + 1}", "[Lv.$lv ${age.name.substringBefore("_")}] $q", opts, ans, "'$ans' is the best match for this Level $lv language challenge.")
        }
    }

    private fun generateScienceQuestions(age: AgeGroup, lv: Int, prefix: String, rng: Random): List<GameQuestionSpecDto> {
        val bank = listOf(
            Triple("What process lets plants turn sunlight into food?", "Photosynthesis", listOf("Evaporation", "Magnetism", "Erosion")),
            Triple("Which force pulls objects toward Earth's center?", "Gravity", listOf("Echo", "Reflection", "Friction")),
            Triple("Which gas makes up most of Earth's atmosphere?", "Nitrogen", listOf("Helium", "Neon", "Argon")),
            Triple("What state of matter has a fixed volume but takes its container's shape?", "Liquid", listOf("Solid", "Plasma", "Vacuum")),
            Triple("Which organ pumps oxygen-rich blood through the body?", "Heart", listOf("Stomach", "Skin", "Skeleton")),
            Triple("What causes ocean tides on Earth?", "The Moon's gravitational pull", listOf("Underwater volcanoes", "Fish swimming", "Cloud shadows")),
            Triple("Which simple machine is a ramp?", "Inclined plane", listOf("Pulley", "Lever", "Wheel")),
            Triple("What type of energy is stored in a stretched rubber band?", "Potential energy", listOf("Sound energy", "Thermal glare", "Static shadow")),
            Triple("Which planet is known for its giant storm, the Great Red Spot?", "Jupiter", listOf("Mercury", "Mars", "Venus")),
            Triple("What instrument measures air temperature?", "Thermometer", listOf("Compass", "Telescope", "Barbell")),
            Triple("Which layer protects Earth from harmful ultraviolet rays?", "Ozone layer", listOf("Crust", "Mantle", "Trench")),
            Triple("What happens when water vapor cools into tiny cloud droplets?", "Condensation", listOf("Combustion", "Fossilization", "Rusting"))
        )
        return bank.mapIndexed { idx, (q, ans, dist) ->
            val opts = uniqueOptions(ans, dist, rng)
            GameQuestionSpecDto("${prefix}_q${idx + 1}", "[Lv.$lv ${age.name.substringBefore("_")}] $q", opts, ans, "'$ans' explains this Level $lv science concept.")
        }
    }

    private fun generateBrainTeaserQuestions(age: AgeGroup, lv: Int, prefix: String, rng: Random): List<GameQuestionSpecDto> {
        val bank = listOf(
            Triple("What has hands and a face, but can't clap or smile?", "A clock", listOf("A robot", "A statue", "A mirror")),
            Triple("What gets wetter the more it dries?", "A towel", listOf("A sponge", "A cloud", "An umbrella")),
            Triple("If you overtake the person in 2nd place in a race, what place are you in?", "2nd place", listOf("1st place", "3rd place", "4th place")),
            Triple("What has keys that open no locks?", "A piano", listOf("A treasure chest", "A doorway", "A safe")),
            Triple("How many months in a year have 28 days?", "All 12 months", listOf("Only 1 month", "6 months", "4 months")),
            Triple("What belongs to you, yet everyone else uses it far more than you do?", "Your name", listOf("Your backpack", "Your shoes", "Your bike")),
            Triple("Which is heavier: 10 pounds of bricks or 10 pounds of feathers?", "They weigh the same", listOf("10 pounds of bricks", "10 pounds of feathers", "Depends on the box")),
            Triple("What travels around the world while staying in the same corner?", "A postage stamp", listOf("An airplane", "A compass", "A cloud")),
            Triple("A rooster lays an egg on top of a slanted barn roof. Which way does it roll?", "Roosters don't lay eggs!", listOf("Left side", "Right side", "Straight down")),
            Triple("What has a neck but no head?", "A bottle", listOf("A turtle", "A giraffe", "A broom")),
            Triple("The more of this there is, the less you see. What is it?", "Darkness", listOf("Sunlight", "Glass", "Snow")),
            Triple("What goes up, yet never comes back down?", "Your age", listOf("A balloon", "A rocket", "A kite"))
        )
        return bank.mapIndexed { idx, (q, ans, dist) ->
            val opts = uniqueOptions(ans, dist, rng)
            GameQuestionSpecDto("${prefix}_q${idx + 1}", "[Lv.$lv Brain Teaser] $q", opts, ans, "Think sideways: '$ans' solves this brain teaser!")
        }
    }
}

