package com.skillquest.core.domain

import kotlinx.serialization.Serializable

@Serializable
data class ContentPackSummaryView(
    val id: String,
    val packKey: String,
    val version: Int,
    val status: String,
    val installedAt: String,
    val activatedAt: String?
)

@Serializable
data class CourseListItemView(
    val courseId: String,
    val slug: String,
    val title: String,
    val description: String,
    val ageGroup: AgeGroup,
    val subjectName: String,
    val objectives: List<String>,
    val totalLessons: Int,
    val completedLessons: Int,
    val enrollmentStatus: String,
    val certificateCode: String?
)

@Serializable
data class LessonPromptQuestionView(
    val id: String,
    val prompt: String,
    val options: List<String>
)

@Serializable
data class LessonDetailView(
    val lessonId: String,
    val courseId: String,
    val sortOrder: Int,
    val title: String,
    val contentType: String,
    val bodyText: String,
    val requiredPracticeAccuracyPct: Double,
    val rewardTokens: Long,
    val isCompleted: Boolean,
    val bestPracticeAccuracyPct: Double,
    val practiceQuestions: List<LessonPromptQuestionView>
)

@Serializable
data class LessonPracticeResultView(
    val lessonId: String,
    val accuracyPct: Double,
    val passed: Boolean,
    val completed: Boolean,
    val tokensAwarded: Long,
    val feedbackLines: List<String>
)

@Serializable
data class CourseAssessmentDetailView(
    val assessmentId: String,
    val courseId: String,
    val passingScorePct: Double,
    val rewardTokens: Long,
    val completionBonusTokens: Long,
    val allLessonsCompleted: Boolean,
    val questions: List<LessonPromptQuestionView>
)

@Serializable
data class CourseAssessmentResultView(
    val courseId: String,
    val scorePct: Double,
    val passed: Boolean,
    val certificateCode: String?,
    val tokensAwarded: Long,
    val newAvailableTokens: Long
)

@Serializable
data class SkillMasteryAssessmentResult(
    val skillId: String,
    val assessmentType: String,
    val scorePct: Double,
    val passed: Boolean,
    val newMasteryScore: Double,
    val newMasteryStatus: MasteryStatus,
    val tokensAwarded: Long
)

@Serializable
data class PolicyScheduleWindow(
    val dayOfWeek: Int,
    val startLocal: String,
    val endLocal: String
)

@Serializable
data class ControlledAppSummary(
    val id: String,
    val catalogKey: String,
    val displayName: String,
    val platform: PlatformType,
    val androidPackageName: String?,
    val webDomains: List<String>,
    val status: ControlledAppStatus
)

@Serializable
data class ActiveSessionView(
    val sessionId: String,
    val childId: String,
    val childName: String,
    val appName: String,
    val authorizedMinutes: Long,
    val startedAt: String,
    val scheduledEndAt: String
)

@Serializable
data class LocalNotificationView(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val isRead: Boolean,
    val createdAt: String
)
