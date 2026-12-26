package com.skillquest.android

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.domain.AnswerFeedbackView
import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.GameCompletionResultView
import com.skillquest.core.domain.GamePromptQuestionView
import com.skillquest.core.domain.GameSessionView
import com.skillquest.core.domain.RevealedAnswerView
import com.skillquest.core.domain.TemplateId
import com.skillquest.core.theme.ThemePaletteTokens
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Reusable Configuration-Driven Native Game Player (PRD §4.3 & §10.4).
 * Renders all 4 templates (`QUIZ_ADVENTURE`, `VISUAL_BUILDER`, `SPELLING_READING`, `LOGIC_PUZZLE`)
 * with age-adaptive sizing, optional Android TextToSpeech audio instructions (essential for Explorer 4-6),
 * core-validated per-question answer checking, and server/core-authoritative completion rewards.
 */
@Composable
fun ActiveGameSessionScreen(
    authority: LocalAuthority,
    childContext: ChildContext,
    session: GameSessionView,
    palette: ThemePaletteTokens,
    audioInstructionsEnabled: Boolean,
    onExitSession: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentIndex by remember(session.sessionId) { mutableIntStateOf(0) }
    var feedback by remember(session.sessionId, currentIndex) { mutableStateOf<AnswerFeedbackView?>(null) }
    var hintText by remember(session.sessionId, currentIndex) { mutableStateOf<String?>(null) }
    var hintsUsedCount by remember(session.sessionId, currentIndex) { mutableIntStateOf(0) }
    var eliminatedOptions by remember(session.sessionId, currentIndex) { mutableStateOf<Set<String>>(emptySet()) }
    var revealedAnswer by remember(session.sessionId, currentIndex) { mutableStateOf<RevealedAnswerView?>(null) }
    var stagedTileOption by remember(session.sessionId, currentIndex) { mutableStateOf<String?>(null) }
    var completionResult by remember(session.sessionId) { mutableStateOf<GameCompletionResultView?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.US
                ttsReady = true
            }
        }
        ttsEngine = instance
        onDispose {
            instance?.stop()
            instance?.shutdown()
        }
    }

    val currentQuestion = session.questions.getOrNull(currentIndex)

    fun speakText(text: String) {
        if (ttsReady) {
            ttsEngine?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sq_prompt")
        }
    }

    LaunchedEffect(currentIndex, audioInstructionsEnabled, ttsReady) {
        if (audioInstructionsEnabled && ttsReady && currentQuestion != null && completionResult == null) {
            speakText("${session.instructions}. ${currentQuestion.prompt}")
        }
    }

    if (completionResult != null) {
        GameCompletionCelebrationView(
            result = completionResult!!,
            palette = palette,
            onDone = onExitSession
        )
        return
    }

    if (currentQuestion == null) return

    val isSolved = feedback?.isCorrect == true

    fun handleOptionCommit(chosenOption: String) {
        if (isSolved) return
        when (val res = authority.games.submitAnswer(
            childContext = childContext,
            sessionId = session.sessionId,
            position = currentQuestion.position,
            selectedOption = chosenOption,
            hintsUsed = hintsUsedCount
        )) {
            is DomainResult.Success -> {
                feedback = res.value
                errorMessage = null
                if (!res.value.isCorrect) {
                    eliminatedOptions = eliminatedOptions + chosenOption
                }
                if (audioInstructionsEnabled) {
                    if (res.value.isCorrect) {
                        speakText("Awesome job! ${res.value.explanation}")
                    } else {
                        speakText("Not quite! Try another answer or tap Hint.")
                    }
                }
            }
            is DomainResult.Failure -> {
                errorMessage = res.error.message
            }
        }
    }

    fun triggerHint() {
        when (val res = authority.games.requestHint(
            childContext = childContext,
            sessionId = session.sessionId,
            position = currentQuestion.position,
            alreadyEliminatedOptions = eliminatedOptions.toList()
        )) {
            is DomainResult.Success -> {
                hintText = res.value.hintText
                hintsUsedCount += 1
                res.value.eliminatedOption?.let { eliminatedOptions = eliminatedOptions + it }
                errorMessage = null
            }
            is DomainResult.Failure -> errorMessage = res.error.message
        }
    }

    fun triggerRevealAnswer() {
        when (val res = authority.games.revealAnswer(
            childContext = childContext,
            sessionId = session.sessionId,
            position = currentQuestion.position
        )) {
            is DomainResult.Success -> {
                revealedAnswer = res.value
                errorMessage = null
            }
            is DomainResult.Failure -> errorMessage = res.error.message
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.backgroundHex))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${session.worldName} · ${session.gameTitle}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(palette.textPrimaryHex)
                )
                Text(
                    text = "Question ${currentIndex + 1} of ${session.questions.size} · Pass ≥ ${session.minimumAccuracyPct.toInt()}% (+${session.rewardTokensOnPass} Tokens)",
                    fontSize = 13.sp,
                    color = Color(palette.textSecondaryHex)
                )
            }
            OutlinedButton(onClick = { speakText("${session.instructions}. ${currentQuestion.prompt}") }) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Read Aloud")
            }
            OutlinedButton(onClick = onExitSession) {
                Icon(Icons.Default.Close, contentDescription = "Exit Game")
            }
        }

        LinearProgressIndicator(
            progress = { (currentIndex + 1).toFloat() / session.questions.size.toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp),
            color = Color(palette.primaryHex)
        )

        if (errorMessage != null) {
            Text(text = errorMessage!!, color = Color(palette.dangerHex), fontWeight = FontWeight.SemiBold)
        }

        if (!isSolved) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = ::triggerHint,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(palette.tokenGoldHex))
                ) {
                    Text(if (hintsUsedCount > 0) "Another Hint" else "Hint")
                }
                OutlinedButton(onClick = ::triggerRevealAnswer) {
                    Text("Reveal Answer")
                }
            }
            hintText?.let { h ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                    border = BorderStroke(1.5.dp, Color(palette.tokenGoldHex)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Hint: $h",
                        color = Color(palette.textPrimaryHex),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            revealedAnswer?.let { rev ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                    border = BorderStroke(1.5.dp, Color(palette.secondaryHex)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Answer Revealed: ${rev.correctAnswer}",
                            fontWeight = FontWeight.Bold,
                            color = Color(palette.secondaryHex)
                        )
                        Text(text = rev.explanation, color = Color(palette.textPrimaryHex))
                        Text(
                            text = "Tap '${rev.correctAnswer}' below to retry and lock it in!",
                            fontSize = 12.sp,
                            color = Color(palette.textSecondaryHex)
                        )
                    }
                }
            }
        }

        val rendererFeedback = if (isSolved) feedback else null

        // Dispatch to the specific configuration-driven Template Renderer
        when (session.templateId) {
            TemplateId.QUIZ_ADVENTURE -> QuizAdventureTemplateRenderer(
                instructions = session.instructions,
                question = currentQuestion,
                feedback = rendererFeedback,
                palette = palette,
                onSelectAnswer = ::handleOptionCommit
            )

            TemplateId.VISUAL_BUILDER -> VisualBuilderTemplateRenderer(
                instructions = session.instructions,
                question = currentQuestion,
                stagedTile = stagedTileOption,
                feedback = rendererFeedback,
                palette = palette,
                onStageTile = { stagedTileOption = it },
                onCommitTile = { stagedTileOption?.let(::handleOptionCommit) }
            )

            TemplateId.SPELLING_READING -> SpellingReadingTemplateRenderer(
                instructions = session.instructions,
                question = currentQuestion,
                feedback = rendererFeedback,
                palette = palette,
                onSpeakClue = { speakText(currentQuestion.prompt) },
                onSelectAnswer = ::handleOptionCommit
            )

            TemplateId.LOGIC_PUZZLE -> LogicPuzzleTemplateRenderer(
                instructions = session.instructions,
                question = currentQuestion,
                feedback = rendererFeedback,
                palette = palette,
                onSelectAnswer = ::handleOptionCommit
            )
        }

        // Instant Core-Verified Feedback & Next / Retry CTA
        if (feedback != null) {
            val fb = feedback!!
            val bannerColor = if (fb.isCorrect) Color(palette.successHex) else Color(palette.dangerHex)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                border = BorderStroke(2.dp, bannerColor),
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = bannerColor)
                        Text(
                            text = if (fb.isCorrect) "Correct!" else "Not quite — try again!",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = bannerColor
                        )
                    }
                    if (fb.isCorrect) {
                        Text(
                            text = fb.explanation,
                            fontSize = palette.bodyFontSizeSp.sp,
                            color = Color(palette.textPrimaryHex)
                        )
                    } else {
                        Text(
                            text = "Pick another choice above to retry, tap Hint for a clue, or tap Reveal Answer.",
                            fontSize = palette.bodyFontSizeSp.sp,
                            color = Color(palette.textSecondaryHex)
                        )
                    }
                    val isLastQuestion = currentIndex == session.questions.lastIndex
                    Button(
                        onClick = {
                            if (!isLastQuestion) {
                                currentIndex += 1
                            } else {
                                scope.launch {
                                    when (val done = authority.games.completeGame(childContext, session.sessionId)) {
                                        is DomainResult.Success -> completionResult = done.value
                                        is DomainResult.Failure -> errorMessage = done.error.message
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(palette.primaryHex)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                    ) {
                        Text(
                            text = when {
                                fb.isCorrect && isLastQuestion -> "Finish Quest & Claim Rewards"
                                fb.isCorrect -> "Next Challenge"
                                isLastQuestion -> "Finish Quest Anyway"
                                else -> "Skip to Next Challenge"
                            },
                            color = Color(palette.onPrimaryHex),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizAdventureTemplateRenderer(
    instructions: String,
    question: GamePromptQuestionView,
    feedback: AnswerFeedbackView?,
    palette: ThemePaletteTokens,
    onSelectAnswer: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Adventure Quest · $instructions",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(palette.secondaryHex)
            )
            Text(
                text = question.prompt,
                fontSize = (palette.bodyFontSizeSp + 3).sp,
                fontWeight = FontWeight.Bold,
                color = Color(palette.textPrimaryHex)
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        question.options.forEach { option ->
            val selected = feedback?.selectedOption == option
            Button(
                onClick = { onSelectAnswer(option) },
                enabled = feedback == null,
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selected) Color(palette.secondaryHex) else Color(palette.primaryHex)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
            ) {
                Text(
                    text = option,
                    fontSize = palette.bodyFontSizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(palette.onPrimaryHex)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualBuilderTemplateRenderer(
    instructions: String,
    question: GamePromptQuestionView,
    stagedTile: String?,
    feedback: AnswerFeedbackView?,
    palette: ThemePaletteTokens,
    onStageTile: (String) -> Unit,
    onCommitTile: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "Visual Workbench · $instructions",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(palette.secondaryHex)
            )
            Text(
                text = question.prompt,
                fontSize = (palette.bodyFontSizeSp + 2).sp,
                fontWeight = FontWeight.Bold,
                color = Color(palette.textPrimaryHex)
            )

            // Interactive Target Construction Slot
            Surface(
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                border = BorderStroke(2.dp, Color(palette.primaryHex)),
                color = Color(palette.backgroundHex),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 76.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stagedTile?.let { "Placed Tile: [ $it ]" } ?: "Tap a manipulative tile below to place it here",
                        fontSize = palette.bodyFontSizeSp.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(palette.textPrimaryHex)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                question.options.forEach { tile ->
                    val isStaged = stagedTile == tile
                    OutlinedButton(
                        onClick = { onStageTile(tile) },
                        enabled = feedback == null,
                        border = BorderStroke(if (isStaged) 3.dp else 1.dp, Color(palette.primaryHex)),
                        modifier = Modifier.defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                    ) {
                        Text(
                            text = tile,
                            fontSize = palette.bodyFontSizeSp.sp,
                            fontWeight = if (isStaged) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = Color(palette.textPrimaryHex)
                        )
                    }
                }
            }

            if (feedback == null) {
                Button(
                    onClick = onCommitTile,
                    enabled = stagedTile != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(palette.secondaryHex)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                ) {
                    Text("Lock In Builder Tile", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SpellingReadingTemplateRenderer(
    instructions: String,
    question: GamePromptQuestionView,
    feedback: AnswerFeedbackView?,
    palette: ThemePaletteTokens,
    onSpeakClue: () -> Unit,
    onSelectAnswer: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Reading & Word Studio",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(palette.secondaryHex)
                )
                OutlinedButton(onClick = onSpeakClue) {
                    Text("Hear Passage / Word")
                }
            }
            Text(
                text = instructions,
                fontSize = 13.sp,
                color = Color(palette.textSecondaryHex)
            )
            Surface(
                color = Color(palette.backgroundHex),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = question.prompt,
                    fontSize = (palette.bodyFontSizeSp + 1).sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(palette.textPrimaryHex),
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        question.options.forEachIndexed { idx, option ->
            val letterPrefix = ('A' + idx)
            OutlinedButton(
                onClick = { onSelectAnswer(option) },
                enabled = feedback == null,
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
            ) {
                Text(
                    text = "$letterPrefix.  $option",
                    fontSize = palette.bodyFontSizeSp.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(palette.textPrimaryHex),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogicPuzzleTemplateRenderer(
    instructions: String,
    question: GamePromptQuestionView,
    feedback: AnswerFeedbackView?,
    palette: ThemePaletteTokens,
    onSelectAnswer: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
        border = BorderStroke(1.dp, Color(palette.secondaryHex)),
        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "LOGIC & CIPHER MATRIX",
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = Color(palette.secondaryHex)
            )
            Text(
                text = instructions,
                fontSize = 13.sp,
                color = Color(palette.textSecondaryHex)
            )
            Surface(
                color = Color(palette.backgroundHex),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = question.prompt,
                    fontSize = (palette.bodyFontSizeSp + 2).sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = Color(palette.textPrimaryHex),
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        question.options.forEach { candidate ->
            Button(
                onClick = { onSelectAnswer(candidate) },
                enabled = feedback == null,
                colors = ButtonDefaults.buttonColors(containerColor = Color(palette.primaryHex)),
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minWidth = 130.dp, minHeight = palette.minTouchTargetDp.dp)
            ) {
                Text(
                    text = candidate,
                    fontSize = palette.bodyFontSizeSp.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = Color(palette.onPrimaryHex)
                )
            }
        }
    }
}

@Composable
private fun GameCompletionCelebrationView(
    result: GameCompletionResultView,
    palette: ThemePaletteTokens,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.backgroundHex))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.EmojiEvents,
            contentDescription = null,
            tint = Color(palette.tokenGoldHex),
            modifier = Modifier.height(64.dp)
        )
        Text(
            text = if (result.passed) "Quest Complete!" else "Quest Finished — Try Again to Pass!",
            fontSize = palette.headlineFontSizeSp.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(palette.textPrimaryHex)
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
            shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Game: ${result.gameTitle}", fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                Text(
                    "Accuracy: ${result.accuracyPct}% (${result.correctCount}/${result.totalQuestions} correct)",
                    color = Color(palette.textPrimaryHex)
                )
                Text(
                    "Tokens Earned: +${result.tokensAwarded} (Wallet Available: ${result.newAvailableTokens})",
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(palette.tokenGoldHex)
                )
                val lvlLabel = if (result.newGameLevel == 0L) "Starter" else "Level ${result.newGameLevel}"
                Text(
                    if (result.leveledUp) "LEVEL UP! Now Adventure $lvlLabel (${result.lifetimeEarnedTokens} lifetime tokens)" else "Adventure $lvlLabel (${result.lifetimeEarnedTokens} lifetime tokens)",
                    color = Color(palette.secondaryHex)
                )
                if (result.rewardBreakdownNote.isNotEmpty()) {
                    Text(
                        result.rewardBreakdownNote,
                        fontSize = 13.sp,
                        color = Color(palette.textSecondaryHex)
                    )
                }
                Text(
                    "Academic Skill Status (Independent): ${result.updatedSkillStatus.name}",
                    color = Color(palette.textSecondaryHex)
                )
                if (result.newlyUnlockedAchievements.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Unlocked Badges: ${result.newlyUnlockedAchievements.joinToString(", ")}",
                        fontWeight = FontWeight.Bold,
                        color = Color(palette.successHex)
                    )
                }
            }
        }
        Button(
            onClick = onDone,
            colors = ButtonDefaults.buttonColors(containerColor = Color(palette.primaryHex)),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
        ) {
            Text("Return to Adventure Map", color = Color(palette.onPrimaryHex), fontWeight = FontWeight.Bold)
        }
    }
}
