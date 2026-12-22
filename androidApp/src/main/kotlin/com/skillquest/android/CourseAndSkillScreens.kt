package com.skillquest.android

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.CourseAssessmentDetailView
import com.skillquest.core.domain.CourseAssessmentResultView
import com.skillquest.core.domain.CourseListItemView
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.LessonDetailView
import com.skillquest.core.domain.LessonPracticeResultView
import com.skillquest.core.theme.ThemePaletteTokens
import kotlinx.coroutines.launch

/**
 * Self-Paced Course Runner UI (PRD §6):
 * - Displays course syllabus, objectives, lessons, and certificate status.
 * - Viewing lesson body text records `markLessonContentViewed` without completing the lesson.
 * - Lesson completion requires passing practice questions; Course completion requires all lessons
 *   plus passing the Final Course Assessment.
 */
@Composable
fun CourseRunnerScreen(
    authority: LocalAuthority,
    childContext: ChildContext,
    course: CourseListItemView,
    palette: ThemePaletteTokens,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var lessons by remember { mutableStateOf<List<LessonDetailView>>(emptyList()) }
    var assessment by remember { mutableStateOf<CourseAssessmentDetailView?>(null) }
    var activeLesson by remember { mutableStateOf<LessonDetailView?>(null) }
    var takingFinalAssessment by remember { mutableStateOf(false) }
    var practiceResult by remember { mutableStateOf<LessonPracticeResultView?>(null) }
    var assessmentResult by remember { mutableStateOf<CourseAssessmentResultView?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val selectedAnswers = remember { mutableStateMapOf<String, String>() }

    fun reloadCourse() {
        authority.courses.enrollChild(childContext, course.courseId)
        lessons = authority.courses.listLessonsForCourse(childContext, course.courseId)
        when (val a = authority.courses.getCourseAssessment(childContext, course.courseId)) {
            is DomainResult.Success -> assessment = a.value
            is DomainResult.Failure -> errorMsg = a.error.message
        }
    }

    LaunchedEffect(course.courseId) { reloadCourse() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.backgroundHex))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = course.title,
                fontSize = palette.headlineFontSizeSp.sp,
                fontWeight = FontWeight.Bold,
                color = Color(palette.textPrimaryHex),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = {
                when {
                    activeLesson != null -> {
                        activeLesson = null
                        practiceResult = null
                        selectedAnswers.clear()
                    }
                    takingFinalAssessment -> {
                        takingFinalAssessment = false
                        assessmentResult = null
                        selectedAnswers.clear()
                    }
                    else -> onBack()
                }
            }) {
                Text("Back")
            }
        }

        if (errorMsg != null) {
            Text(errorMsg!!, color = Color(palette.dangerHex), fontWeight = FontWeight.SemiBold)
        }

        if (activeLesson != null) {
            val lesson = activeLesson!!
            LaunchedEffect(lesson.lessonId) {
                authority.courses.markLessonContentViewed(childContext, lesson.lessonId)
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Lesson ${lesson.sortOrder}: ${lesson.title}", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                    Surface(color = Color(palette.backgroundHex), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(lesson.bodyText, fontSize = palette.bodyFontSizeSp.sp, color = Color(palette.textPrimaryHex), modifier = Modifier.padding(14.dp))
                    }
                    Text("Practice Check (Pass ≥ ${lesson.requiredPracticeAccuracyPct.toInt()}% to complete lesson)", fontWeight = FontWeight.SemiBold, color = Color(palette.secondaryHex))
                    lesson.practiceQuestions.forEach { q ->
                        Text(q.prompt, fontWeight = FontWeight.SemiBold, color = Color(palette.textPrimaryHex))
                        q.options.forEach { opt ->
                            val picked = selectedAnswers[q.id] == opt
                            OutlinedButton(
                                onClick = { selectedAnswers[q.id] = opt },
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                            ) {
                                Text(if (picked) "✓ $opt" else opt, color = Color(palette.textPrimaryHex))
                            }
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                when (val res = authority.courses.submitLessonPractice(childContext, lesson.lessonId, selectedAnswers.toMap())) {
                                    is DomainResult.Success -> {
                                        practiceResult = res.value
                                        reloadCourse()
                                    }
                                    is DomainResult.Failure -> errorMsg = res.error.message
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(palette.primaryHex)),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                    ) {
                        Text("Submit Practice (+${lesson.rewardTokens} Tokens)", color = Color(palette.onPrimaryHex))
                    }
                    practiceResult?.let { pr ->
                        Text(
                            text = "Accuracy: ${pr.accuracyPct}% · ${if (pr.completed) "LESSON COMPLETED (+${pr.tokensAwarded}t)" else "Not passed yet — review and try again!"}",
                            fontWeight = FontWeight.Bold,
                            color = if (pr.completed) Color(palette.successHex) else Color(palette.dangerHex)
                        )
                    }
                }
            }
            return@Column
        }

        if (takingFinalAssessment && assessment != null) {
            val a = assessment!!
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Final Course Assessment (Pass ≥ ${a.passingScorePct.toInt()}%)", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                    a.questions.forEach { q ->
                        Text(q.prompt, fontWeight = FontWeight.SemiBold, color = Color(palette.textPrimaryHex))
                        q.options.forEach { opt ->
                            val picked = selectedAnswers[q.id] == opt
                            OutlinedButton(
                                onClick = { selectedAnswers[q.id] = opt },
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                            ) {
                                Text(if (picked) "✓ $opt" else opt, color = Color(palette.textPrimaryHex))
                            }
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                when (val res = authority.courses.submitCourseAssessment(childContext, course.courseId, selectedAnswers.toMap())) {
                                    is DomainResult.Success -> {
                                        assessmentResult = res.value
                                        reloadCourse()
                                    }
                                    is DomainResult.Failure -> errorMsg = res.error.message
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(palette.primaryHex)),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                    ) {
                        Text("Submit Final Assessment", color = Color(palette.onPrimaryHex))
                    }
                    assessmentResult?.let { ar ->
                        Text(
                            text = if (ar.passed) {
                                "PASSED (${ar.scorePct}%)! Certificate: ${ar.certificateCode} · +${ar.tokensAwarded} Tokens"
                            } else {
                                "Score: ${ar.scorePct}% — Review lessons and try again!"
                            },
                            fontWeight = FontWeight.Bold,
                            color = if (ar.passed) Color(palette.successHex) else Color(palette.dangerHex)
                        )
                    }
                }
            }
            return@Column
        }

        // Course Syllabus Overview
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
            shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(course.description, color = Color(palette.textPrimaryHex))
                Text("Objectives: ${course.objectives.joinToString(" · ")}", fontSize = 13.sp, color = Color(palette.textSecondaryHex))
                if (course.certificateCode != null) {
                    Text("★ Earned Certificate: ${course.certificateCode}", fontWeight = FontWeight.Bold, color = Color(palette.successHex))
                }
            }
        }

        lessons.forEach { lesson ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${lesson.sortOrder}. ${lesson.title}", fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                        Text(
                            if (lesson.isCompleted) "Completed (${lesson.bestPracticeAccuracyPct}%)" else "Pending Practice (+${lesson.rewardTokens}t)",
                            fontSize = 13.sp,
                            color = if (lesson.isCompleted) Color(palette.successHex) else Color(palette.textSecondaryHex)
                        )
                    }
                    Button(onClick = {
                        selectedAnswers.clear()
                        practiceResult = null
                        activeLesson = lesson
                    }) {
                        Text(if (lesson.isCompleted) "Review" else "Open")
                    }
                }
            }
        }

        val assess = assessment
        if (assess != null) {
            Button(
                onClick = {
                    selectedAnswers.clear()
                    assessmentResult = null
                    takingFinalAssessment = true
                },
                enabled = assess.allLessonsCompleted,
                colors = ButtonDefaults.buttonColors(containerColor = Color(palette.secondaryHex)),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
            ) {
                Text(
                    if (assess.allLessonsCompleted) {
                        "Take Final Course Assessment (+${assess.rewardTokens + assess.completionBonusTokens} Tokens)"
                    } else {
                        "Complete all lessons first to unlock Final Assessment"
                    }
                )
            }
        }
    }
}
