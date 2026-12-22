package com.skillquest.core.courses

import com.skillquest.core.content.GameQuestionSpecDto
import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.CourseAssessmentDetailView
import com.skillquest.core.domain.CourseAssessmentResultView
import com.skillquest.core.domain.CourseListItemView
import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.LessonDetailView
import com.skillquest.core.domain.LessonPracticeResultView
import com.skillquest.core.domain.LessonPromptQuestionView
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.core.tokens.DeterministicLedgerKeys
import com.skillquest.core.tokens.TokenLedgerEngine
import com.skillquest.db.SkillQuestDatabase
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/**
 * Self-Paced Course Management Engine (PRD §6).
 *
 * Strict Anti-Bypass Rules:
 * 1. Opening or viewing lesson content (`markLessonContentViewed`) NEVER marks a lesson complete
 *    and NEVER awards tokens.
 * 2. Lesson completion requires passing the practice exercises (`accuracyPct >= requiredPracticeAccuracy`).
 * 3. Final course assessment & certificate completion require ALL course lessons to be completed
 *    AND achieving `scorePct >= passingScore`.
 * 4. Token awards use deterministic idempotency keys (`EARN:LESSON`, `EARN:COURSE_ASSESSMENT`).
 */
class CourseEngine(
    private val db: SkillQuestDatabase,
    private val tokens: TokenLedgerEngine,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun listCoursesForChild(childContext: ChildContext, includeAllAges: Boolean = false): List<CourseListItemView> {
        val rows = if (includeAllAges) {
            db.skillQuestQueries.selectAllCourses().executeAsList().map {
                Triple(it.id, it.slug, it.subject_name) to it
            }.map { it.second }.let { list ->
                list.map { c ->
                    buildCourseView(childContext, c.id, c.slug, c.title, c.description, AgeGroup.valueOf(c.age_group), c.subject_name, c.objectives_json)
                }
            }
        } else {
            db.skillQuestQueries.selectCoursesByAgeGroup(childContext.ageGroup.name).executeAsList().map { c ->
                buildCourseView(childContext, c.id, c.slug, c.title, c.description, AgeGroup.valueOf(c.age_group), c.subject_name, c.objectives_json)
            }
        }
        return rows
    }

    private fun buildCourseView(
        childContext: ChildContext,
        courseId: String,
        slug: String,
        title: String,
        description: String,
        ageGroup: AgeGroup,
        subjectName: String,
        objectivesJson: String
    ): CourseListItemView {
        val lessons = db.skillQuestQueries.selectLessonsByCourse(courseId).executeAsList()
        val progress = db.skillQuestQueries.selectLessonProgressByCourse(childContext.familyId, childContext.childId, courseId)
            .executeAsList()
        val enrollment = db.skillQuestQueries.selectCourseEnrollment(childContext.familyId, childContext.childId, courseId)
            .executeAsOneOrNull()
        val completion = enrollment?.let {
            db.skillQuestQueries.selectCourseCompletionByEnrollment(childContext.familyId, it.id).executeAsOneOrNull()
        }
        val objectives = runCatching {
            json.decodeFromString(ListSerializer(String.serializer()), objectivesJson)
        }.getOrDefault(emptyList())

        return CourseListItemView(
            courseId = courseId,
            slug = slug,
            title = title,
            description = description,
            ageGroup = ageGroup,
            subjectName = subjectName,
            objectives = objectives,
            totalLessons = lessons.size,
            completedLessons = progress.count { it.completed_at != null },
            enrollmentStatus = enrollment?.status ?: "NOT_ENROLLED",
            certificateCode = completion?.certificate_code
        )
    }

    fun enrollChild(childContext: ChildContext, courseId: String): DomainResult<Unit> {
        db.skillQuestQueries.selectCourseById(courseId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Course $courseId not found"))
        val nowStr = clock.nowUtc().toString()
        db.skillQuestQueries.insertCourseEnrollmentIfAbsent(
            id = ids.newUuid(),
            familyId = childContext.familyId,
            childId = childContext.childId,
            courseId = courseId,
            enrolledAt = nowStr,
            createdAt = nowStr,
            updatedAt = nowStr
        )
        return DomainResult.Success(Unit)
    }

    fun listLessonsForCourse(childContext: ChildContext, courseId: String): List<LessonDetailView> {
        val lessons = db.skillQuestQueries.selectLessonsByCourse(courseId).executeAsList()
        val progressById = db.skillQuestQueries.selectLessonProgressByCourse(childContext.familyId, childContext.childId, courseId)
            .executeAsList().associateBy { it.lesson_id }

        return lessons.map { l ->
            val p = progressById[l.id]
            val questions = json.decodeFromString(ListSerializer(GameQuestionSpecDto.serializer()), l.practice_json)
                .map { q -> LessonPromptQuestionView(id = q.id, prompt = q.prompt, options = q.options) }
            LessonDetailView(
                lessonId = l.id,
                courseId = l.course_id,
                sortOrder = l.sort_order.toInt(),
                title = l.title,
                contentType = l.content_type,
                bodyText = l.content_json,
                requiredPracticeAccuracyPct = l.required_practice_accuracy,
                rewardTokens = l.reward_tokens,
                isCompleted = p?.completed_at != null,
                bestPracticeAccuracyPct = p?.best_practice_accuracy ?: 0.0,
                practiceQuestions = questions
            )
        }
    }

    /**
     * Records that a child viewed the lesson content. Explicitly does NOT complete the lesson or award tokens!
     */
    fun markLessonContentViewed(childContext: ChildContext, lessonId: String): DomainResult<Unit> {
        val lesson = db.skillQuestQueries.selectLessonById(lessonId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Lesson $lessonId not found"))
        enrollChild(childContext, lesson.course_id)
        val existing = db.skillQuestQueries.selectLessonProgressByChildAndLesson(
            childContext.familyId,
            childContext.childId,
            lessonId
        ).executeAsOneOrNull()
        val nowStr = clock.nowUtc().toString()
        db.skillQuestQueries.upsertLessonProgress(
            id = existing?.id ?: ids.newUuid(),
            familyId = childContext.familyId,
            childId = childContext.childId,
            lessonId = lessonId,
            contentViewed = 1L,
            practiceAttempts = existing?.practice_attempts ?: 0L,
            bestPracticeAccuracy = existing?.best_practice_accuracy ?: 0.0,
            practicePassed = existing?.practice_passed ?: 0L,
            completedAt = existing?.completed_at,
            createdAt = existing?.created_at ?: nowStr,
            updatedAt = nowStr
        )
        return DomainResult.Success(Unit)
    }

    suspend fun submitLessonPractice(
        childContext: ChildContext,
        lessonId: String,
        answersByQuestionId: Map<String, String>
    ): DomainResult<LessonPracticeResultView> {
        val lesson = db.skillQuestQueries.selectLessonById(lessonId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Lesson $lessonId not found"))
        enrollChild(childContext, lesson.course_id)

        val questions = json.decodeFromString(ListSerializer(GameQuestionSpecDto.serializer()), lesson.practice_json)
        if (questions.isEmpty()) {
            return DomainResult.Failure(DomainError.Conflict("Lesson has no practice questions"))
        }

        var correct = 0
        val feedback = mutableListOf<String>()
        for (q in questions) {
            val chosen = answersByQuestionId[q.id]
            if (chosen == q.correctAnswer) {
                correct++
                feedback += "${q.prompt} -> Correct!"
            } else {
                feedback += "${q.prompt} -> Needs review (${q.explanation})"
            }
        }

        val accuracyPct = ((correct.toDouble() * 1000.0) / questions.size.toDouble()).roundToInt() / 10.0
        val passed = accuracyPct >= lesson.required_practice_accuracy
        val existing = db.skillQuestQueries.selectLessonProgressByChildAndLesson(
            childContext.familyId,
            childContext.childId,
            lessonId
        ).executeAsOneOrNull()
        val nowStr = clock.nowUtc().toString()

        db.skillQuestQueries.upsertLessonProgress(
            id = existing?.id ?: ids.newUuid(),
            familyId = childContext.familyId,
            childId = childContext.childId,
            lessonId = lessonId,
            contentViewed = 1L,
            practiceAttempts = (existing?.practice_attempts ?: 0L) + 1L,
            bestPracticeAccuracy = accuracyPct,
            practicePassed = if (passed) 1L else 0L,
            completedAt = if (passed) nowStr else null,
            createdAt = existing?.created_at ?: nowStr,
            updatedAt = nowStr
        )

        var awarded = 0L
        if (passed && lesson.reward_tokens > 0L && existing?.completed_at == null) {
            val earn = tokens.postSystemEarn(
                familyId = childContext.familyId,
                childId = childContext.childId,
                amount = lesson.reward_tokens,
                sourceActivity = "COURSE_LESSON",
                sourceEntityId = lessonId,
                idempotencyKey = DeterministicLedgerKeys.earnLesson(childContext.childId, lessonId),
                note = "Completed lesson: ${lesson.title}"
            )
            if (earn is DomainResult.Success) {
                awarded = lesson.reward_tokens
            }
        }

        val enrollment = db.skillQuestQueries.selectCourseEnrollment(childContext.familyId, childContext.childId, lesson.course_id).executeAsOne()
        if (enrollment.status == "ENROLLED") {
            db.skillQuestQueries.updateCourseEnrollmentStatus("IN_PROGRESS", null, nowStr, childContext.familyId, enrollment.id)
        }

        return DomainResult.Success(
            LessonPracticeResultView(
                lessonId = lessonId,
                accuracyPct = accuracyPct,
                passed = passed,
                completed = passed || existing?.completed_at != null,
                tokensAwarded = awarded,
                feedbackLines = feedback
            )
        )
    }

    fun getCourseAssessment(childContext: ChildContext, courseId: String): DomainResult<CourseAssessmentDetailView> {
        val course = db.skillQuestQueries.selectCourseById(courseId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Course $courseId not found"))
        val assessment = db.skillQuestQueries.selectCourseAssessmentByCourse(courseId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Course assessment not configured"))

        val lessons = db.skillQuestQueries.selectLessonsByCourse(courseId).executeAsList()
        val completedCount = db.skillQuestQueries.selectLessonProgressByCourse(childContext.familyId, childContext.childId, courseId)
            .executeAsList().count { it.completed_at != null }

        val questions = json.decodeFromString(ListSerializer(GameQuestionSpecDto.serializer()), assessment.questions_json)
            .map { q -> LessonPromptQuestionView(id = q.id, prompt = q.prompt, options = q.options) }

        return DomainResult.Success(
            CourseAssessmentDetailView(
                assessmentId = assessment.id,
                courseId = courseId,
                passingScorePct = assessment.passing_score,
                rewardTokens = assessment.reward_tokens,
                completionBonusTokens = course.completion_bonus_tokens,
                allLessonsCompleted = completedCount >= lessons.size,
                questions = questions
            )
        )
    }

    suspend fun submitCourseAssessment(
        childContext: ChildContext,
        courseId: String,
        answersByQuestionId: Map<String, String>
    ): DomainResult<CourseAssessmentResultView> {
        val course = db.skillQuestQueries.selectCourseById(courseId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Course $courseId not found"))
        val assessment = db.skillQuestQueries.selectCourseAssessmentByCourse(courseId).executeAsOneOrNull()
            ?: return DomainResult.Failure(DomainError.NotFound("Course assessment not configured"))

        enrollChild(childContext, courseId)
        val enrollment = db.skillQuestQueries.selectCourseEnrollment(childContext.familyId, childContext.childId, courseId).executeAsOne()

        // Idempotent if already completed
        val existingCompletion = db.skillQuestQueries.selectCourseCompletionByEnrollment(childContext.familyId, enrollment.id)
            .executeAsOneOrNull()
        if (existingCompletion != null) {
            val wallet = db.skillQuestQueries.selectWalletByChild(childContext.familyId, childContext.childId).executeAsOne()
            return DomainResult.Success(
                CourseAssessmentResultView(
                    courseId = courseId,
                    scorePct = existingCompletion.final_score,
                    passed = true,
                    certificateCode = existingCompletion.certificate_code,
                    tokensAwarded = existingCompletion.tokens_awarded,
                    newAvailableTokens = wallet.available_balance
                )
            )
        }

        // Strict PRD §6 Gate: all prerequisite lessons must be completed via practice first!
        val lessons = db.skillQuestQueries.selectLessonsByCourse(courseId).executeAsList()
        val completedCount = db.skillQuestQueries.selectLessonProgressByCourse(childContext.familyId, childContext.childId, courseId)
            .executeAsList().count { it.completed_at != null }
        if (completedCount < lessons.size) {
            return DomainResult.Failure(
                DomainError.Conflict("Complete all ${lessons.size} course lessons ($completedCount done) before taking the final assessment")
            )
        }

        val questions = json.decodeFromString(ListSerializer(GameQuestionSpecDto.serializer()), assessment.questions_json)
        val correct = questions.count { answersByQuestionId[it.id] == it.correctAnswer }
        val scorePct = ((correct.toDouble() * 1000.0) / questions.size.coerceAtLeast(1).toDouble()).roundToInt() / 10.0
        val passed = scorePct >= maxOf(assessment.passing_score, course.min_assessment_score)

        var awarded = 0L
        var certCode: String? = null

        if (passed) {
            val totalReward = assessment.reward_tokens + course.completion_bonus_tokens
            if (totalReward > 0L) {
                when (val res = tokens.postSystemEarn(
                    familyId = childContext.familyId,
                    childId = childContext.childId,
                    amount = totalReward,
                    sourceActivity = "COURSE_COMPLETION",
                    sourceEntityId = courseId,
                    idempotencyKey = DeterministicLedgerKeys.earnCourseAssessment(enrollment.id),
                    note = "Passed course: ${course.title}"
                )) {
                    is DomainResult.Failure -> return res
                    is DomainResult.Success -> awarded = totalReward
                }
            }

            val nowStr = clock.nowUtc().toString()
            certCode = "SQ-${course.slug.take(4).uppercase()}-${ids.newUuid().take(8).uppercase()}"
            db.transaction {
                db.skillQuestQueries.updateCourseEnrollmentStatus(
                    status = "COMPLETED",
                    completedAt = nowStr,
                    updatedAt = nowStr,
                    familyId = childContext.familyId,
                    enrollmentId = enrollment.id
                )
                db.skillQuestQueries.insertCourseCompletion(
                    id = ids.newUuid(),
                    familyId = childContext.familyId,
                    childId = childContext.childId,
                    enrollmentId = enrollment.id,
                    finalScore = scorePct,
                    certificateCode = certCode!!,
                    tokensAwarded = awarded,
                    createdAt = nowStr
                )
            }
        }

        val wallet = db.skillQuestQueries.selectWalletByChild(childContext.familyId, childContext.childId).executeAsOne()
        return DomainResult.Success(
            CourseAssessmentResultView(
                courseId = courseId,
                scorePct = scorePct,
                passed = passed,
                certificateCode = certCode,
                tokensAwarded = awarded,
                newAvailableTokens = wallet.available_balance
            )
        )
    }
}
