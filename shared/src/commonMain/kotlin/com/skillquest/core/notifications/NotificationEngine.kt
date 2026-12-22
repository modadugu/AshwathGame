package com.skillquest.core.notifications

import com.skillquest.core.domain.DomainError
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.LocalNotificationView
import com.skillquest.core.domain.MasteryStatus
import com.skillquest.core.domain.ParentContext
import com.skillquest.core.ports.ClockPort
import com.skillquest.core.ports.IdGeneratorPort
import com.skillquest.db.SkillQuestDatabase

/**
 * Local Notifications & Weekly Parent Learning Summary Engine (PRD §18 & ARCHITECTURE §10).
 * Generates in-app weekly parent digests and retention reminders without transmitting child data off-device.
 */
class NotificationEngine(
    private val db: SkillQuestDatabase,
    private val clock: ClockPort,
    private val ids: IdGeneratorPort
) {
    fun generateWeeklyParentSummary(parentContext: ParentContext): DomainResult<LocalNotificationView> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val children = db.skillQuestQueries.selectActiveChildrenByFamily(parentContext.familyId).executeAsList()
        var totalPassed = 0L
        var totalMastered = 0
        var totalCourses = 0

        for (c in children) {
            totalPassed += db.skillQuestQueries.countPassedGamesByChild(parentContext.familyId, c.id).executeAsOne()
            totalMastered += db.skillQuestQueries.selectAllChildSkillProgress(parentContext.familyId, c.id).executeAsList()
                .count { it.mastery_status == MasteryStatus.MASTERED.name }
            totalCourses += db.skillQuestQueries.selectCourseCompletionsByChild(parentContext.familyId, c.id).executeAsList().size
        }

        val nowStr = clock.nowUtc().toString()
        val id = ids.newUuid()
        val title = "Weekly Learning Summary"
        val body = "${children.size} children · $totalPassed games passed · $totalMastered skills mastered · $totalCourses courses completed."

        db.skillQuestQueries.insertLocalNotification(
            id = id,
            familyId = parentContext.familyId,
            recipient = "PARENT",
            type = "WEEKLY_SUMMARY",
            title = title,
            body = body,
            createdAt = nowStr
        )

        return DomainResult.Success(
            LocalNotificationView(
                id = id,
                type = "WEEKLY_SUMMARY",
                title = title,
                body = body,
                isRead = false,
                createdAt = nowStr
            )
        )
    }

    fun listParentNotifications(parentContext: ParentContext, limit: Long = 20): DomainResult<List<LocalNotificationView>> {
        if (parentContext.isExpired(clock.nowUtc())) {
            return DomainResult.Failure(DomainError.ParentSessionExpired())
        }
        val rows = db.skillQuestQueries.selectNotificationsByRecipient(
            familyId = parentContext.familyId,
            recipient = "PARENT",
            limit = limit.coerceIn(1, 100)
        ).executeAsList()
        return DomainResult.Success(
            rows.map {
                LocalNotificationView(
                    id = it.id,
                    type = it.type,
                    title = it.title,
                    body = it.body,
                    isRead = it.read_at != null,
                    createdAt = it.created_at
                )
            }
        )
    }
}
