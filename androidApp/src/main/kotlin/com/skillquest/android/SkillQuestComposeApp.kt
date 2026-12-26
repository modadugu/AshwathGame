package com.skillquest.android

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.AchievementItemView
import com.skillquest.core.domain.ChildContext
import com.skillquest.core.domain.ChildProgressOverview
import com.skillquest.core.domain.CourseListItemView
import com.skillquest.core.domain.ChildSummary
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.FamilySummary
import com.skillquest.core.domain.GameCatalogItemView
import com.skillquest.core.domain.GameHistoryItemView
import com.skillquest.core.domain.GameSessionView
import com.skillquest.core.domain.LearningRecommendationView
import com.skillquest.core.domain.MissionItemView
import com.skillquest.core.domain.ParentContext
import com.skillquest.core.domain.RedemptionItemView
import com.skillquest.core.domain.RewardAvailability
import com.skillquest.core.domain.RewardStoreItemView
import com.skillquest.core.domain.TokenTransactionRecord
import com.skillquest.core.domain.WalletSummary
import com.skillquest.core.domain.WorldView
import com.skillquest.core.theme.SkillQuestDesignTokens
import com.skillquest.core.theme.ThemePaletteTokens
import kotlinx.coroutines.launch

private sealed class AppRoute {
    data object FirstRunSetup : AppRoute()
    data object ProfilePicker : AppRoute()
    data object ParentPinGate : AppRoute()
    data class ParentDashboard(val context: ParentContext) : AppRoute()
    data class ChildShell(val context: ChildContext, val summary: ChildSummary) : AppRoute()
}

private val AVATAR_PRESETS = listOf(
    "fox-explorer" to "Fox Explorer",
    "owl-scholar" to "Owl Scholar",
    "astro-nova" to "Astro Nova",
    "knight-valor" to "Knight Valor",
    "robo-spark" to "Robo Spark",
    "dolphin-wave" to "Dolphin Wave"
)

@Composable
fun SkillQuestRootApp(authority: LocalAuthority) {
    var family by remember { mutableStateOf<FamilySummary?>(authority.family.getConfiguredFamily()) }
    var children by remember {
        mutableStateOf(family?.let { authority.family.listChildren(it.id) }.orEmpty())
    }
    var route by remember {
        mutableStateOf<AppRoute>(
            if (family == null) AppRoute.FirstRunSetup else AppRoute.ProfilePicker
        )
    }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(family?.id) {
        authority.reconcilePendingSessions()
        authority.family.checkAndRecordClockHealth()
    }

    fun reloadFamilyState() {
        val current = authority.family.getConfiguredFamily()
        family = current
        children = current?.let { authority.family.listChildren(it.id) }.orEmpty()
    }

    when (val currentRoute = route) {
        AppRoute.FirstRunSetup -> FirstRunFamilySetupScreen(
            errorMessage = statusBanner,
            onSubmit = { famName, tz, parentName, pin ->
                scope.launch {
                    when (val res = authority.family.setupFamily(famName, tz, parentName, pin)) {
                        is DomainResult.Success -> {
                            statusBanner = null
                            reloadFamilyState()
                            route = AppRoute.ProfilePicker
                        }
                        is DomainResult.Failure -> statusBanner = res.error.message
                    }
                }
            }
        )

        AppRoute.ProfilePicker -> ProfilePickerScreen(
            family = family,
            children = children,
            bannerMessage = statusBanner,
            onSelectChild = { child ->
                scope.launch {
                    val fam = family ?: return@launch
                    when (val res = authority.family.selectChildProfile(fam.id, child.id)) {
                        is DomainResult.Success -> {
                            statusBanner = null
                            route = AppRoute.ChildShell(res.value, child)
                        }
                        is DomainResult.Failure -> statusBanner = res.error.message
                    }
                }
            },
            onOpenParentPin = {
                statusBanner = null
                route = AppRoute.ParentPinGate
            }
        )

        AppRoute.ParentPinGate -> ParentPinGateScreen(
            errorMessage = statusBanner,
            onCancel = {
                statusBanner = null
                route = AppRoute.ProfilePicker
            },
            onVerify = { pin ->
                when (val res = authority.family.verifyParentPin(pin)) {
                    is DomainResult.Success -> {
                        statusBanner = null
                        route = AppRoute.ParentDashboard(res.value)
                    }
                    is DomainResult.Failure -> statusBanner = res.error.message
                }
            }
        )

        is AppRoute.ParentDashboard -> ParentModeDashboardScreen(
            authority = authority,
            parentContext = currentRoute.context,
            children = children,
            onChildrenChanged = { reloadFamilyState() },
            onExitParentMode = {
                reloadFamilyState()
                route = AppRoute.ProfilePicker
            }
        )

        is AppRoute.ChildShell -> ChildModeFiveTabShell(
            authority = authority,
            childContext = currentRoute.context,
            initialChild = currentRoute.summary,
            onSwitchProfile = {
                reloadFamilyState()
                route = AppRoute.ProfilePicker
            }
        )
    }
}

@Composable
private fun FirstRunFamilySetupScreen(
    errorMessage: String?,
    onSubmit: (familyName: String, timezone: String, parentName: String, pin: String) -> Unit
) {
    val tokens = SkillQuestDesignTokens.parentControl
    var familyName by remember { mutableStateOf("") }
    var timezone by remember { mutableStateOf("America/New_York") }
    var parentName by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(tokens.backgroundHex))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Clocky the Finder + PlayControl",
            fontSize = tokens.headlineFontSizeSp.sp,
            fontWeight = FontWeight.Bold,
            color = Color(tokens.textPrimaryHex)
        )
        Text(
            text = "On-Device Family Setup — No Ads, No Tracking, 100% Local",
            fontSize = tokens.bodyFontSizeSp.sp,
            color = Color(tokens.textSecondaryHex)
        )
        if (errorMessage != null) {
            Text(text = errorMessage, color = Color(tokens.dangerHex), fontWeight = FontWeight.SemiBold)
        }
        OutlinedTextField(
            value = familyName,
            onValueChange = { familyName = it },
            label = { Text("Family Name") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = timezone,
            onValueChange = { timezone = it },
            label = { Text("IANA Timezone (e.g. America/New_York)") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = parentName,
            onValueChange = { parentName = it },
            label = { Text("Parent / Guardian Name") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it.filter(Char::isDigit).take(12) },
            label = { Text("Parent Mode PIN (6-12 digits)") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { onSubmit(familyName, timezone, parentName, pin) },
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = tokens.minTouchTargetDp.dp)
        ) {
            Text("Initialize Local Family Vault")
        }
    }
}

@Composable
private fun ProfilePickerScreen(
    family: FamilySummary?,
    children: List<ChildSummary>,
    bannerMessage: String?,
    onSelectChild: (ChildSummary) -> Unit,
    onOpenParentPin: () -> Unit
) {
    val tokens = SkillQuestDesignTokens.parentControl
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(tokens.backgroundHex))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = family?.displayName?.let { if (it == "SkillQuest Family") "Clocky the Finder Family" else it }
                        ?: "Clocky the Finder Family",
                    fontSize = tokens.headlineFontSizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(tokens.textPrimaryHex)
                )
                Text(
                    text = "Who is learning today?",
                    fontSize = tokens.bodyFontSizeSp.sp,
                    color = Color(tokens.textSecondaryHex)
                )
            }
            OutlinedButton(onClick = onOpenParentPin) {
                Icon(Icons.Default.Lock, contentDescription = null)
                Text(" Parent Mode")
            }
        }

        if (bannerMessage != null) {
            Text(text = bannerMessage, color = Color(tokens.dangerHex), fontWeight = FontWeight.Medium)
        }

        if (children.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No child profiles yet", fontWeight = FontWeight.SemiBold)
                    Text("Open Parent Mode to create your first child profile with lock-by-default protections.")
                }
            }
        } else {
            children.forEach { child ->
                val childTheme = SkillQuestDesignTokens.forAgeGroup(child.ageGroup)
                val avatarLabel = AVATAR_PRESETS.firstOrNull { it.first == child.avatarPresetId }?.second ?: child.avatarPresetId
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(childTheme.surfaceHex)),
                    shape = RoundedCornerShape(childTheme.cornerRadiusDp.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${child.displayName} ($avatarLabel)",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(childTheme.textPrimaryHex)
                            )
                            Text(
                                text = "${childTheme.label} · Grade ${child.gradeLevel} · Game Lv.${child.gameLevel}",
                                color = Color(childTheme.textSecondaryHex)
                            )
                        }
                        Button(
                            onClick = { onSelectChild(child) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(childTheme.primaryHex)),
                            modifier = Modifier.defaultMinSize(minHeight = childTheme.minTouchTargetDp.dp)
                        ) {
                            Text("Play", color = Color(childTheme.onPrimaryHex))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentPinGateScreen(
    errorMessage: String?,
    onCancel: () -> Unit,
    onVerify: (String) -> Unit
) {
    val tokens = SkillQuestDesignTokens.parentControl
    var pin by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(tokens.backgroundHex))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Enter Parent PIN",
            fontSize = tokens.headlineFontSizeSp.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Protected by hardware-keystore HMAC + PBKDF2-SHA256 (5 failed tries locks for 15 minutes).",
            color = Color(tokens.textSecondaryHex)
        )
        if (errorMessage != null) {
            Text(text = errorMessage, color = Color(tokens.dangerHex), fontWeight = FontWeight.SemiBold)
        }
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it.filter(Char::isDigit).take(12) },
            label = { Text("6-12 Digit Parent PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel) { Text("Back") }
            Button(onClick = { onVerify(pin) }) { Text("Unlock Parent Mode") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChildModeFiveTabShell(
    authority: LocalAuthority,
    childContext: ChildContext,
    initialChild: ChildSummary,
    onSwitchProfile: () -> Unit
) {
    val palette: ThemePaletteTokens = SkillQuestDesignTokens.forAgeGroup(childContext.ageGroup)
    val scope = rememberCoroutineScope()
    val uuidGen = remember { RandomUuidGenerator() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeSession by remember { mutableStateOf<GameSessionView?>(null) }
    var activeCourse by remember { mutableStateOf<CourseListItemView?>(null) }
    var selectedWorldFilter by remember { mutableStateOf<String?>(null) }

    var wallet by remember { mutableStateOf<WalletSummary?>(null) }
    var transactions by remember { mutableStateOf<List<TokenTransactionRecord>>(emptyList()) }
    var progress by remember { mutableStateOf<ChildProgressOverview?>(null) }
    var worlds by remember { mutableStateOf<List<WorldView>>(emptyList()) }
    var games by remember { mutableStateOf<List<GameCatalogItemView>>(emptyList()) }
    var courses by remember { mutableStateOf<List<CourseListItemView>>(emptyList()) }
    var recommendations by remember { mutableStateOf<List<LearningRecommendationView>>(emptyList()) }
    var missions by remember { mutableStateOf<List<MissionItemView>>(emptyList()) }
    var achievements by remember { mutableStateOf<List<AchievementItemView>>(emptyList()) }
    var gameHistory by remember { mutableStateOf<List<GameHistoryItemView>>(emptyList()) }
    var rewardsCatalog by remember { mutableStateOf<List<RewardStoreItemView>>(emptyList()) }
    var redemptions by remember { mutableStateOf<List<RedemptionItemView>>(emptyList()) }

    var avatarId by remember { mutableStateOf(initialChild.avatarPresetId) }
    var audioEnabled by remember { mutableStateOf(initialChild.audioInstructionsEnabled) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    fun refreshChildState() {
        scope.launch {
            when (val w = authority.tokens.getWallet(childContext.familyId, childContext.childId)) {
                is DomainResult.Success -> wallet = w.value
                is DomainResult.Failure -> Unit
            }
            when (val txs = authority.tokens.listTransactions(childContext.familyId, childContext.childId, limit = 15)) {
                is DomainResult.Success -> transactions = txs.value
                is DomainResult.Failure -> Unit
            }
            worlds = authority.games.listWorlds()
            val allChildGames = authority.games.listGamesForChild(childContext, worldSlug = null)
            games = authority.games.listGamesForChild(childContext, worldSlug = selectedWorldFilter)
            courses = authority.courses.listCoursesForChild(childContext)
            when (val p = authority.skills.getChildProgressOverview(childContext.familyId, childContext.childId)) {
                is DomainResult.Success -> progress = p.value
                is DomainResult.Failure -> Unit
            }
            when (val rec = authority.skills.getAdaptiveRecommendations(childContext.familyId, childContext.childId, allChildGames)) {
                is DomainResult.Success -> recommendations = rec.value
                is DomainResult.Failure -> Unit
            }
            missions = authority.missions.listDailyMissions(childContext)
            achievements = authority.missions.listAchievements(childContext.familyId, childContext.childId)
            gameHistory = authority.games.listGameHistory(childContext.familyId, childContext.childId, limit = 15)
            rewardsCatalog = authority.rewards.listRewardsForChild(childContext)
            redemptions = authority.rewards.listRedemptionsForChild(childContext.familyId, childContext.childId)
        }
    }

    LaunchedEffect(childContext.childId, selectedTab, selectedWorldFilter, activeSession) {
        if (activeSession == null) {
            refreshChildState()
        }
    }

    fun launchGame(gameId: String) {
        when (val started = authority.games.startGame(childContext, gameId)) {
            is DomainResult.Success -> {
                statusMessage = null
                activeSession = started.value
            }
            is DomainResult.Failure -> statusMessage = started.error.message
        }
    }

    // Full-screen Native Game Session Player or Course Runner
    if (activeSession != null) {
        ActiveGameSessionScreen(
            authority = authority,
            childContext = childContext,
            session = activeSession!!,
            palette = palette,
            audioInstructionsEnabled = audioEnabled,
            onExitSession = {
                activeSession = null
                refreshChildState()
            }
        )
        return
    }
    if (activeCourse != null) {
        CourseRunnerScreen(
            authority = authority,
            childContext = childContext,
            course = activeCourse!!,
            palette = palette,
            onBack = {
                activeCourse = null
                refreshChildState()
            }
        )
        return
    }

    val tabs = listOf(
        "Home" to Icons.Default.Home,
        "Explore Worlds" to Icons.Default.Explore,
        "My Progress" to Icons.AutoMirrored.Filled.TrendingUp,
        "Rewards Store" to Icons.Default.CardGiftcard,
        "My Profile" to Icons.Default.AccountCircle
    )

    Scaffold(
        containerColor = Color(palette.backgroundHex),
        bottomBar = {
            NavigationBar(containerColor = Color(palette.surfaceHex)) {
                tabs.forEachIndexed { idx, (label, icon) ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = {
                            statusMessage = null
                            selectedTab = idx
                        },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Persistent Child Adventure Status Header (PRD §4.2)
            val avatarLabel = AVATAR_PRESETS.firstOrNull { it.first == avatarId }?.second ?: avatarId
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${initialChild.displayName} · $avatarLabel",
                                fontSize = palette.headlineFontSizeSp.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(palette.textPrimaryHex)
                            )
                            val lvlLabel = if ((progress?.gameLevel ?: initialChild.gameLevel) == 0L) "Starter" else "Lv.${progress?.gameLevel ?: initialChild.gameLevel}"
                            val streakSuffix = if ((progress?.streakDays ?: 0L) > 0L) " · 🔥 ${progress?.streakDays}d Streak" else ""
                            Text(
                                text = "${palette.label} · Adventure $lvlLabel (${progress?.lifetimeEarnedTokens ?: 0} Tokens$streakSuffix)",
                                fontSize = 14.sp,
                                color = Color(palette.textSecondaryHex)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${wallet?.availableBalance ?: 0} Tokens",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(palette.tokenGoldHex)
                            )
                            if ((wallet?.pendingBalance ?: 0L) > 0L) {
                                Text(
                                    text = "(${wallet?.pendingBalance} Reserved)",
                                    fontSize = 12.sp,
                                    color = Color(palette.textSecondaryHex)
                                )
                            }
                        }
                    }
                    val tokensPerLvl = (progress?.tokensPerLevel ?: 50L).coerceAtLeast(1L)
                    val levelProgress = ((progress?.tokensIntoCurrentLevel ?: 0L).toFloat() / tokensPerLvl.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { levelProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = Color(palette.secondaryHex)
                    )
                    Text(
                        text = progress?.levelUpBlockerNote
                            ?: "Worlds for Lv.${(progress?.gameLevel ?: 0L) + 1}: ${progress?.completedWorldsForNextLevel ?: 0}/${progress?.requiredWorldsForNextLevel ?: 3} · ${progress?.tokensRemainingForNextLevel ?: 50} tokens to go",
                        fontSize = 12.sp,
                        color = Color(palette.textSecondaryHex)
                    )
                }
            }

            if (statusMessage != null) {
                Text(
                    text = statusMessage!!,
                    color = Color(palette.primaryHex),
                    fontWeight = FontWeight.SemiBold
                )
            }

            when (selectedTab) {
                // 1. HOME DASHBOARD (PRD §4.2)
                0 -> {
                    // Daily Missions
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Today's Missions",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(palette.textPrimaryHex)
                            )
                            missions.forEach { m ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m.title, fontWeight = FontWeight.SemiBold, color = Color(palette.textPrimaryHex))
                                        Text(
                                            "Progress: ${m.progress}/${m.target} · +${m.rewardTokens} Tokens (${m.status})",
                                            fontSize = 13.sp,
                                            color = Color(palette.textSecondaryHex)
                                        )
                                    }
                                    if (m.canClaim) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    when (val tx = authority.missions.claimMissionReward(childContext, m.missionId, m.periodKey)) {
                                                        is DomainResult.Success -> {
                                                            statusMessage = "Claimed +${tx.value.amount} mission tokens!"
                                                            refreshChildState()
                                                        }
                                                        is DomainResult.Failure -> statusMessage = tx.error.message
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(palette.successHex)),
                                            modifier = Modifier.defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                                        ) {
                                            Text("Claim +${m.rewardTokens}")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Recommended Learning Activities & Next Unlockable Skill
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Recommended Quests",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(palette.textPrimaryHex)
                            )
                            Text(
                                text = "Next Skill Focus: ${progress?.nextUnlockableSkillName ?: "All current skills explored!"}",
                                fontSize = 13.sp,
                                color = Color(palette.secondaryHex)
                            )
                            recommendations.forEach { rec ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${rec.game.title} (${rec.game.worldName})",
                                            fontWeight = FontWeight.Bold,
                                            color = Color(palette.textPrimaryHex)
                                        )
                                        Text(
                                            text = rec.reason,
                                            fontSize = 13.sp,
                                            color = Color(palette.textSecondaryHex)
                                        )
                                    }
                                    Button(
                                        onClick = { launchGame(rec.game.gameId) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(palette.primaryHex)),
                                        modifier = Modifier.defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                                    ) {
                                        Text("Play", color = Color(palette.onPrimaryHex))
                                    }
                                }
                            }
                        }
                    }

                    // Recent Achievements & Rewards Shortcut
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val unlocked = achievements.filter { it.isUnlocked }
                            Text(
                                text = "Recent Achievements (${unlocked.size}/${achievements.size})",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(palette.textPrimaryHex)
                            )
                            if (unlocked.isEmpty()) {
                                Text(
                                    "Complete your first adventure game to earn your first badge!",
                                    color = Color(palette.textSecondaryHex)
                                )
                            } else {
                                unlocked.take(3).forEach { ach ->
                                    Text("★ ${ach.title} — ${ach.description}", color = Color(palette.successHex))
                                }
                            }
                            OutlinedButton(
                                onClick = { selectedTab = 3 },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                            ) {
                                Text("Open Rewards Store")
                            }
                        }
                    }
                }

                // 2. EXPLORE WORLDS (PRD §4.3 — 4 Adventure Worlds + Config-Driven Games)
                1 -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedWorldFilter == null,
                            onClick = { selectedWorldFilter = null },
                            label = { Text("All 4 Worlds") }
                        )
                        worlds.forEach { w ->
                            FilterChip(
                                selected = selectedWorldFilter == w.slug,
                                onClick = { selectedWorldFilter = w.slug },
                                label = { Text(w.name) }
                            )
                        }
                    }

                    games.forEach { g ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                            shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "${g.worldName} · ${g.templateId.name.replace('_', ' ')}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(palette.secondaryHex)
                                )
                                Text(
                                    text = g.title,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(palette.textPrimaryHex)
                                )
                                Text(
                                    text = "Skill: ${g.primarySkillName} · ${g.difficulty.name} · ${g.questionCount} Challenges · +${g.rewardTokens} Tokens",
                                    fontSize = 13.sp,
                                    color = Color(palette.textSecondaryHex)
                                )
                                Text(
                                    text = g.instructions,
                                    fontSize = palette.bodyFontSizeSp.sp,
                                    color = Color(palette.textPrimaryHex)
                                )
                                Button(
                                    onClick = { launchGame(g.gameId) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(palette.primaryHex)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                                ) {
                                    Text("Start Quest (+${g.rewardTokens} Tokens)", color = Color(palette.onPrimaryHex))
                                }
                            }
                        }
                    }

                    if (courses.isNotEmpty()) {
                        Text(
                            text = "Self-Paced Learning Courses",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(palette.textPrimaryHex)
                        )
                        courses.forEach { c ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                                shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${c.title} (${c.subjectName})", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                                    Text("${c.completedLessons}/${c.totalLessons} Lessons · Status: ${c.enrollmentStatus}", fontSize = 13.sp, color = Color(palette.textSecondaryHex))
                                    Button(
                                        onClick = { activeCourse = c },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(palette.secondaryHex)),
                                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                                    ) {
                                        Text(if (c.certificateCode != null) "Completed (View Certificate)" else "Open Course")
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. MY PROGRESS (PRD §5.4 — Separate Game Level vs Academic Skill Mastery)
                2 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Adventure World Progress (Lifetime Tokens)", fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                            val lvl = progress?.gameLevel ?: 0L
                            val lvlLabel = if (lvl == 0L) "Starter" else "Level $lvl"
                            Text(
                                "$lvlLabel · ${progress?.lifetimeEarnedTokens ?: 0} Lifetime Tokens · ${progress?.tokensRemainingForNextLevel ?: 50} tokens to Level ${lvl + 1} · Worlds: ${progress?.completedWorldsForNextLevel ?: 0}/${progress?.requiredWorldsForNextLevel ?: 3}",
                                color = Color(palette.secondaryHex)
                            )
                            Text(
                                "Note: Levels are based on lifetime earned tokens + exploring multiple worlds. Spending tokens on rewards never reduces your level.",
                                fontSize = 12.sp,
                                color = Color(palette.textSecondaryHex)
                            )
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Academic Skill Progression Tree", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                            progress?.skillNodes.orEmpty().forEach { node ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${node.skillName} (${node.subjectName}) — ${node.masteryStatus.name}",
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(palette.textPrimaryHex)
                                    )
                                    Text(
                                        text = "Lv.${node.currentLevelNumber} ${node.currentLevelTitle} · Accuracy: ${node.accuracyPct}% (${node.totalAttempts} attempts) · Mastery Index: ${node.masteryScore}",
                                        fontSize = 13.sp,
                                        color = Color(palette.textSecondaryHex)
                                    )
                                }
                            }
                        }
                    }

                    if (gameHistory.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                            shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Recent Completed Quests", fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                                gameHistory.forEach { h ->
                                    Text(
                                        text = "• ${h.gameTitle} (${h.worldName}): ${h.accuracyPct}% · ${if (h.passed) "PASSED (+${h.tokensAwarded}t)" else "PRACTICED"}",
                                        fontSize = 13.sp,
                                        color = Color(palette.textSecondaryHex)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. REWARDS STORE (PRD §7.4 & ADR-006 — Real Family Rewards + Honest NOT_CONNECTED App Time)
                3 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Available Rewards Catalog", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                            if (rewardsCatalog.isEmpty()) {
                                Text(
                                    "Ask a parent in Parent Mode to add rewards to your store!",
                                    color = Color(palette.textSecondaryHex)
                                )
                            } else {
                                rewardsCatalog.forEach { item ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color(palette.backgroundHex)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(palette.textPrimaryHex),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "${item.tokenCost} Tokens",
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = Color(palette.tokenGoldHex)
                                                )
                                            }
                                            Text(
                                                text = item.availabilityNote,
                                                fontSize = 12.sp,
                                                color = if (item.availability == RewardAvailability.AVAILABLE) {
                                                    Color(palette.successHex)
                                                } else {
                                                    Color(palette.dangerHex)
                                                }
                                            )
                                            if (item.availability == RewardAvailability.AVAILABLE) {
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            when (val req = authority.rewards.requestRewardRedemption(
                                                                childContext = childContext,
                                                                rewardId = item.rewardId,
                                                                priceTierId = item.priceTierId,
                                                                operationId = uuidGen.newUuid()
                                                            )) {
                                                                is DomainResult.Success -> {
                                                                    statusMessage = "Requested '${req.value.rewardTitle}' — ${req.value.tokenCost} tokens reserved pending Parent approval!"
                                                                    refreshChildState()
                                                                }
                                                                is DomainResult.Failure -> statusMessage = req.error.message
                                                            }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(palette.primaryHex)),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                                                ) {
                                                    Text("Request Reward (${item.tokenCost} Tokens)", color = Color(palette.onPrimaryHex))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (redemptions.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                            shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("My Reward Requests", fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                                redemptions.forEach { req ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${req.rewardTitle} (${req.tokenCost}t)", fontWeight = FontWeight.SemiBold, color = Color(palette.textPrimaryHex))
                                            Text("Status: ${req.status}${req.rejectionReason?.let { " — $it" }.orEmpty()}", fontSize = 12.sp, color = Color(palette.textSecondaryHex))
                                        }
                                        if (req.status == "PENDING_APPROVAL") {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        when (val res = authority.rewards.cancelPendingRedemptionByChild(
                                                            childContext = childContext,
                                                            requestId = req.requestId,
                                                            operationId = uuidGen.newUuid()
                                                        )) {
                                                            is DomainResult.Success -> {
                                                                statusMessage = "Cancelled request & refunded ${res.value.tokenCost} tokens."
                                                                refreshChildState()
                                                            }
                                                            is DomainResult.Failure -> statusMessage = res.error.message
                                                        }
                                                    }
                                                }
                                            ) {
                                                Text("Cancel")
                                            }
                                        } else if (req.status == "APPROVED" && req.rewardType == "APP_TIME") {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        when (val res = authority.playControl.startAppTimeSession(
                                                            childContext = childContext,
                                                            requestId = req.requestId,
                                                            operationId = uuidGen.newUuid()
                                                        )) {
                                                            is DomainResult.Success -> {
                                                                statusMessage = "Unlocked ${res.value.appName} for ${res.value.authorizedMinutes} min!"
                                                                refreshChildState()
                                                            }
                                                            is DomainResult.Failure -> statusMessage = res.error.message
                                                        }
                                                    }
                                                }
                                            ) {
                                                Text("Start")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (transactions.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                            shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Token Wallet Ledger", fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                                transactions.forEach { tx ->
                                    Text(
                                        text = "• [${tx.type.name}] ${tx.amount}t (${tx.sourceActivity}) → Avail: ${tx.availableAfter}t, Pend: ${tx.pendingAfter}t",
                                        fontSize = 12.sp,
                                        color = Color(palette.textSecondaryHex)
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. MY PROFILE (Avatar Customization, Audio Toggle, Achievements, Switch Profile)
                4 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(palette.surfaceHex)),
                        shape = RoundedCornerShape(palette.cornerRadiusDp.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Choose Your Adventure Avatar", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AVATAR_PRESETS.forEach { (presetKey, label) ->
                                    FilterChip(
                                        selected = avatarId == presetKey,
                                        onClick = {
                                            avatarId = presetKey
                                            authority.family.updateChildOwnPreferences(
                                                childContext = childContext,
                                                avatarPresetId = presetKey,
                                                audioInstructionsEnabled = audioEnabled
                                            )
                                            statusMessage = "Avatar updated to $label!"
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Read Instructions Aloud (Voice Audio)", color = Color(palette.textPrimaryHex))
                                Switch(
                                    checked = audioEnabled,
                                    onCheckedChange = { enabled ->
                                        audioEnabled = enabled
                                        authority.family.updateChildOwnPreferences(
                                            childContext = childContext,
                                            avatarPresetId = avatarId,
                                            audioInstructionsEnabled = enabled
                                        )
                                        statusMessage = if (enabled) "Voice instructions enabled." else "Voice instructions muted."
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Achievements Gallery", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(palette.textPrimaryHex))
                            achievements.forEach { ach ->
                                Text(
                                    text = "${if (ach.isUnlocked) "★ UNLOCKED" else "☆ LOCKED"} · ${ach.title} — ${ach.description}",
                                    fontSize = 13.sp,
                                    color = if (ach.isUnlocked) Color(palette.successHex) else Color(palette.textSecondaryHex)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onSwitchProfile,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = palette.minTouchTargetDp.dp)
                            ) {
                                Text("Exit to Family Profile Picker")
                            }
                        }
                    }
                }
            }
        }
    }
}
