package com.skillquest.core.content

import com.skillquest.core.crypto.CryptoPrimitives
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.db.SkillQuestDatabase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Validates and atomically installs configuration-driven JSON content packs into SQLite
 * (`content_packs`, `subjects`, `worlds`, `skills`, `skill_levels`, `games`, `game_versions`,
 * `game_questions`, `missions`, and `achievements`).
 *
 * Idempotent on `(packKey, version)` when checksum matches.
 */
class ContentPackInstaller(
    private val db: SkillQuestDatabase,
    private val validator: ContentPackValidator,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {
    private val json = Json { encodeDefaults = true }

    fun installBundledPackJson(rawJson: String): DomainResult<ContentPackDto> =
        installPackJson(rawJson = rawJson, source = "BUNDLED")

    fun installPackJson(rawJson: String, source: String = "BUNDLED"): DomainResult<ContentPackDto> {
        val safeSource = if (source == "REMOTE") "REMOTE" else "BUNDLED"
        val report = validator.validateJson(rawJson)
        if (!report.isValid || report.pack == null) {
            return DomainResult.Failure(
                DomainError.Validation("contentPack", report.errors.joinToString("; "))
            )
        }
        val pack = report.pack
        val checksum = CryptoPrimitives.sha256Hex(rawJson)
        val existing = db.skillQuestQueries.selectContentPackByKeyAndVersion(
            packKey = pack.packKey,
            version = pack.version.toLong()
        ).executeAsOneOrNull()

        if (existing != null && existing.checksum_sha256 == checksum && existing.status == "ACTIVE") {
            return DomainResult.Success(pack)
        }

        val nowStr = clock.nowUtc().toString()
        val packId = existing?.id ?: ids.newUuid()

        db.transaction {
            db.skillQuestQueries.upsertContentPack(
                id = packId,
                packKey = pack.packKey,
                version = pack.version.toLong(),
                minAppVersion = pack.minAppVersion,
                schemaVersion = pack.schemaVersion.toLong(),
                ageGroupsJson = json.encodeToString(pack.ageGroups.map { it.name }),
                checksumSha256 = checksum,
                source = safeSource,
                status = "ACTIVE",
                installedAt = nowStr,
                activatedAt = nowStr,
                createdAt = nowStr,
                updatedAt = nowStr
            )

            // 1. Subjects
            val subjectIdBySlug = mutableMapOf<String, String>()
            for (subj in pack.subjects) {
                val existingSubj = db.skillQuestQueries.selectSubjectBySlug(subj.slug).executeAsOneOrNull()
                val subjId = existingSubj?.id ?: ids.newUuid()
                db.skillQuestQueries.upsertSubject(
                    id = subjId,
                    slug = subj.slug,
                    name = subj.name,
                    sortOrder = subj.sortOrder.toLong(),
                    createdAt = existingSubj?.created_at ?: nowStr,
                    updatedAt = nowStr
                )
                subjectIdBySlug[subj.slug] = subjId
            }

            // 2. Worlds
            val worldIdBySlug = mutableMapOf<String, String>()
            for (world in pack.worlds) {
                val existingWorld = db.skillQuestQueries.selectWorldBySlug(world.slug).executeAsOneOrNull()
                val worldId = existingWorld?.id ?: ids.newUuid()
                val subjId = subjectIdBySlug.getValue(world.subjectSlug)
                db.skillQuestQueries.upsertWorld(
                    id = worldId,
                    slug = world.slug,
                    name = world.name,
                    subjectId = subjId,
                    themeKey = world.themeKey,
                    createdAt = existingWorld?.created_at ?: nowStr,
                    updatedAt = nowStr
                )
                worldIdBySlug[world.slug] = worldId
            }

            // 3. Skills (two passes so prerequisiteSkillSlug resolves cleanly)
            val skillIdBySlug = mutableMapOf<String, String>()
            for (sk in pack.skills) {
                val existingSkill = db.skillQuestQueries.selectSkillBySlug(sk.slug).executeAsOneOrNull()
                val skillId = existingSkill?.id ?: ids.newUuid()
                db.skillQuestQueries.upsertSkill(
                    id = skillId,
                    subjectId = subjectIdBySlug.getValue(sk.subjectSlug),
                    worldId = worldIdBySlug.getValue(sk.worldSlug),
                    slug = sk.slug,
                    name = sk.name,
                    ageGroup = sk.ageGroup.name,
                    prerequisiteSkillId = null,
                    sortOrder = sk.sortOrder.toLong(),
                    createdAt = existingSkill?.created_at ?: nowStr,
                    updatedAt = nowStr
                )
                skillIdBySlug[sk.slug] = skillId

                for (lvl in sk.levels) {
                    db.skillQuestQueries.upsertSkillLevel(
                        id = ids.newUuid(),
                        skillId = skillId,
                        levelNumber = lvl.levelNumber.toLong(),
                        title = lvl.title,
                        difficulty = lvl.difficulty.name,
                        minAssessmentScore = lvl.minAssessmentScore,
                        requiredChallengeTypes = lvl.requiredChallengeTypes.toLong(),
                        requiresRetentionPass = if (lvl.requiresRetentionPass) 1L else 0L,
                        masteryRewardTokens = lvl.masteryRewardTokens,
                        createdAt = nowStr,
                        updatedAt = nowStr
                    )
                }
            }
            for (sk in pack.skills) {
                val prereqSlug = sk.prerequisiteSkillSlug ?: continue
                val skillId = skillIdBySlug.getValue(sk.slug)
                db.skillQuestQueries.upsertSkill(
                    id = skillId,
                    subjectId = subjectIdBySlug.getValue(sk.subjectSlug),
                    worldId = worldIdBySlug.getValue(sk.worldSlug),
                    slug = sk.slug,
                    name = sk.name,
                    ageGroup = sk.ageGroup.name,
                    prerequisiteSkillId = skillIdBySlug[prereqSlug],
                    sortOrder = sk.sortOrder.toLong(),
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
            }

            // 4. Games, Versions & Questions
            for (g in pack.games) {
                val existingGame = db.skillQuestQueries.selectGameBySlug(g.slug).executeAsOneOrNull()
                val gameId = existingGame?.id ?: ids.newUuid()
                val skillId = skillIdBySlug.getValue(g.primarySkillSlug)
                db.skillQuestQueries.upsertGame(
                    id = gameId,
                    slug = g.slug,
                    worldId = worldIdBySlug.getValue(g.worldSlug),
                    primarySkillId = skillId,
                    title = g.title,
                    ageGroup = g.ageGroup.name,
                    templateId = g.templateId.name,
                    activeVersionId = existingGame?.active_version_id,
                    createdAt = existingGame?.created_at ?: nowStr,
                    updatedAt = nowStr
                )

                val existingVer = db.skillQuestQueries.selectGameVersionByGameAndNumber(
                    gameId = gameId,
                    versionNumber = g.versionNumber.toLong()
                ).executeAsOneOrNull()
                val versionId = existingVer?.id ?: ids.newUuid()

                db.skillQuestQueries.upsertGameVersion(
                    id = versionId,
                    gameId = gameId,
                    versionNumber = g.versionNumber.toLong(),
                    templateVersion = g.templateVersion.toLong(),
                    difficulty = g.difficulty.name,
                    durationMinutes = g.durationMinutes.toLong(),
                    rewardTokens = g.rewardTokens,
                    questionCount = g.questions.size.toLong(),
                    minimumAccuracy = g.minimumAccuracy,
                    instructionsJson = g.instructions,
                    configJson = """{"templateId":"${g.templateId.name}","templateVersion":${g.templateVersion}}""",
                    contentPackId = packId,
                    status = "ACTIVE",
                    createdAt = existingVer?.created_at ?: nowStr,
                    updatedAt = nowStr
                )

                db.skillQuestQueries.deleteQuestionsForGameVersion(versionId)
                for (q in g.questions) {
                    db.skillQuestQueries.insertGameQuestion(
                        id = "${versionId}_${q.id}",
                        gameVersionId = versionId,
                        skillId = skillId,
                        difficulty = g.difficulty.name,
                        questionType = g.templateId.name,
                        promptJson = q.prompt,
                        optionsJson = json.encodeToString(q.options),
                        answerJson = q.correctAnswer,
                        explanationJson = q.explanation,
                        createdAt = nowStr,
                        updatedAt = nowStr
                    )
                }

                db.skillQuestQueries.setGameActiveVersion(
                    versionId = versionId,
                    updatedAt = nowStr,
                    gameId = gameId
                )
            }

            // 5. Missions
            for (m in pack.missions) {
                db.skillQuestQueries.upsertMission(
                    id = ids.newUuid(),
                    slug = m.slug,
                    title = m.title,
                    type = m.type,
                    ageGroup = m.ageGroup.name,
                    criteriaJson = """{"targetCount":${m.targetCount}}""",
                    rewardTokens = m.rewardTokens,
                    contentPackId = packId,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
            }

            // 6. Achievements
            for (a in pack.achievements) {
                db.skillQuestQueries.upsertAchievement(
                    id = ids.newUuid(),
                    slug = a.slug,
                    title = a.title,
                    description = a.description,
                    category = a.category,
                    criteriaJson = """{"ruleType":"${a.ruleType}","threshold":${a.threshold}}""",
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
            }

            // 7. Skill Standard & Retention Assessments (1 per skill level)
            for (sk in pack.skills) {
                val skillId = skillIdBySlug.getValue(sk.slug)
                val firstLevel = db.skillQuestQueries.selectFirstSkillLevel(skillId).executeAsOneOrNull() ?: continue
                db.skillQuestQueries.upsertAssessment(
                    id = "assess_std_${sk.slug}_l1",
                    skillLevelId = firstLevel.id,
                    type = "STANDARD",
                    passingScore = firstLevel.min_assessment_score,
                    timeLimitSeconds = 600L,
                    contentPackId = packId,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
                db.skillQuestQueries.upsertAssessment(
                    id = "assess_ret_${sk.slug}_l1",
                    skillLevelId = firstLevel.id,
                    type = "RETENTION",
                    passingScore = firstLevel.min_assessment_score,
                    timeLimitSeconds = 420L,
                    contentPackId = packId,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
            }

            // 8. Self-Paced Courses, Lessons & Course Assessments
            for (c in pack.courses) {
                val existingCourse = db.skillQuestQueries.selectCourseBySlug(c.slug).executeAsOneOrNull()
                val courseId = existingCourse?.id ?: ids.newUuid()
                val subjId = subjectIdBySlug.getValue(c.subjectSlug)
                db.skillQuestQueries.upsertCourse(
                    id = courseId,
                    slug = c.slug,
                    title = c.title,
                    description = c.description,
                    ageGroup = c.ageGroup.name,
                    subjectId = subjId,
                    objectivesJson = json.encodeToString(c.objectives),
                    minAssessmentScore = c.minAssessmentScore,
                    completionBonusTokens = c.completionBonusTokens,
                    contentPackId = packId,
                    createdAt = existingCourse?.created_at ?: nowStr,
                    updatedAt = nowStr
                )

                for (l in c.lessons) {
                    db.skillQuestQueries.upsertLesson(
                        id = "${courseId}_lesson_${l.sortOrder}",
                        courseId = courseId,
                        sortOrder = l.sortOrder.toLong(),
                        title = l.title,
                        contentType = l.contentType,
                        contentJson = l.bodyText,
                        practiceJson = json.encodeToString(l.practiceQuestions),
                        requiredPracticeAccuracy = l.requiredPracticeAccuracy,
                        rewardTokens = l.rewardTokens,
                        createdAt = nowStr,
                        updatedAt = nowStr
                    )
                }

                db.skillQuestQueries.upsertCourseAssessment(
                    id = "${courseId}_final_assessment",
                    courseId = courseId,
                    passingScore = c.assessment.passingScore,
                    questionsJson = json.encodeToString(c.assessment.questions),
                    rewardTokens = c.assessment.rewardTokens,
                    createdAt = nowStr,
                    updatedAt = nowStr
                )
            }

            // Mark any prior versions of the same packKey as ROLLED_BACK / SUPERSEDED when a newer version activates
            db.skillQuestQueries.selectAllContentPacks().executeAsList()
                .filter { it.pack_key == pack.packKey && it.id != packId && it.status == "ACTIVE" }
                .forEach { old ->
                    db.skillQuestQueries.updateContentPackStatus(
                        status = "INSTALLED",
                        activatedAt = old.activated_at,
                        updatedAt = nowStr,
                        packId = old.id
                    )
                }
        }

        return DomainResult.Success(pack)
    }

    fun listInstalledPacks(): List<com.skillquest.core.domain.ContentPackSummaryView> =
        db.skillQuestQueries.selectAllContentPacks().executeAsList().map { p ->
            com.skillquest.core.domain.ContentPackSummaryView(
                id = p.id,
                packKey = p.pack_key,
                version = p.version.toInt(),
                status = p.status,
                installedAt = p.installed_at,
                activatedAt = p.activated_at
            )
        }

    /**
     * Rolls back an active content pack to its previous installed version without an app rebuild (PRD §10.3).
     * Restores the active game_versions pointers for games in that pack.
     */
    fun rollbackPack(packKey: String): DomainResult<com.skillquest.core.domain.ContentPackSummaryView> {
        val packs = db.skillQuestQueries.selectAllContentPacks().executeAsList()
            .filter { it.pack_key == packKey }
            .sortedByDescending { it.version }

        val active = packs.firstOrNull { it.status == "ACTIVE" }
            ?: return DomainResult.Failure(DomainError.NotFound("No active pack found for '$packKey'"))
        val previous = packs.firstOrNull { it.version < active.version }
            ?: return DomainResult.Failure(DomainError.Conflict("No previous installed version available to roll back '$packKey'"))

        val nowStr = clock.nowUtc().toString()
        db.transaction {
            db.skillQuestQueries.updateContentPackStatus(
                status = "ROLLED_BACK",
                activatedAt = active.activated_at,
                updatedAt = nowStr,
                packId = active.id
            )
            db.skillQuestQueries.updateContentPackStatus(
                status = "ACTIVE",
                activatedAt = nowStr,
                updatedAt = nowStr,
                packId = previous.id
            )

            // Restore game_versions pointers belonging to `previous`
            val prevVersions = db.skillQuestQueries.selectGameVersionsByContentPack(previous.id).executeAsList()
            for (pv in prevVersions) {
                val allForGame = db.skillQuestQueries.selectGameVersionsByGame(pv.game_id).executeAsList()
                for (gv in allForGame) {
                    val targetStatus = if (gv.id == pv.id) "ACTIVE" else "SUPERSEDED"
                    db.skillQuestQueries.updateGameVersionStatus(targetStatus, nowStr, gv.id)
                }
                db.skillQuestQueries.setGameActiveVersion(pv.id, nowStr, pv.game_id)
            }
        }

        return DomainResult.Success(
            com.skillquest.core.domain.ContentPackSummaryView(
                id = previous.id,
                packKey = previous.pack_key,
                version = previous.version.toInt(),
                status = "ACTIVE",
                installedAt = previous.installed_at,
                activatedAt = nowStr
            )
        )
    }
}
