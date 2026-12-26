package com.skillquest.android

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skillquest.android.enforcement.AndroidEnforcementRuntime
import com.skillquest.core.authority.LocalAuthority
import com.skillquest.core.crypto.RandomUuidGenerator
import com.skillquest.core.domain.ActiveSessionView
import com.skillquest.core.domain.AgeGroup
import com.skillquest.core.domain.AuditLogEntry
import com.skillquest.core.domain.ChildLevelHorizonView
import com.skillquest.core.domain.ChildProgressOverview
import com.skillquest.core.domain.ChildSummary
import com.skillquest.core.domain.ContentPackSummaryView
import com.skillquest.core.domain.ContentRefreshReportView
import com.skillquest.core.domain.Difficulty
import com.skillquest.core.domain.DomainResult
import com.skillquest.core.domain.EmergencyLockScope
import com.skillquest.core.domain.EnforcementHealth
import com.skillquest.core.domain.ParentContext
import com.skillquest.core.domain.ParentOverviewMetrics
import com.skillquest.core.domain.RedemptionItemView
import com.skillquest.core.domain.TransactionDirection
import com.skillquest.core.theme.SkillQuestDesignTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full Phase 1 Parent Control Center (PRD §11):
 * - Tab 0: Family Overview & Emergency Lock & Honest Enforcement Status
 * - Tab 1: Children Management, Separate Academic Skill Progress & Audited Token Adjustments
 * - Tab 2: Rewards Creation & Pending Redemption Approval / Rejection Queue
 * - Tab 3: Immutable Local Audit Trail
 */
@Composable
fun ParentModeDashboardScreen(
    authority: LocalAuthority,
    parentContext: ParentContext,
    children: List<ChildSummary>,
    onChildrenChanged: () -> Unit,
    onExitParentMode: () -> Unit
) {
    val tokens = SkillQuestDesignTokens.parentControl
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uuidGen = remember { RandomUuidGenerator() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var overview by remember { mutableStateOf<ParentOverviewMetrics?>(null) }
    var health by remember { mutableStateOf<EnforcementHealth?>(null) }
    var pendingRequests by remember { mutableStateOf<List<RedemptionItemView>>(emptyList()) }
    var activeSessions by remember { mutableStateOf<List<ActiveSessionView>>(emptyList()) }
    var installedPacks by remember { mutableStateOf<List<ContentPackSummaryView>>(emptyList()) }
    var auditEntries by remember { mutableStateOf<List<AuditLogEntry>>(emptyList()) }
    var childProgressMap by remember { mutableStateOf<Map<String, ChildProgressOverview>>(emptyMap()) }
    var childDifficultiesMap by remember { mutableStateOf<Map<String, Set<Difficulty>>>(emptyMap()) }
    var childWorldsGateMap by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var childHorizons by remember { mutableStateOf<List<ChildLevelHorizonView>>(emptyList()) }
    var githubRepo by remember { mutableStateOf("modadugu/AshwathGame") }
    var githubBranch by remember { mutableStateOf("main") }
    var isRefreshingLevels by remember { mutableStateOf(false) }
    var lastRefreshReport by remember { mutableStateOf<ContentRefreshReportView?>(null) }

    var childName by remember { mutableStateOf("") }
    var birthYear by remember { mutableStateOf("2018") }
    var gradeLevel by remember { mutableStateOf("2") }
    var selectedAgeGroup by remember { mutableStateOf(AgeGroup.ADVENTURER_7_9) }
    var newChildDifficulties by remember { mutableStateOf(setOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)) }

    var newRewardTitle by remember { mutableStateOf("") }
    var newRewardCost by remember { mutableStateOf("100") }
    var tempUnlockMinutesText by remember { mutableStateOf("15") }
    var tempUnlockRemainingSec by remember { mutableIntStateOf(AndroidEnforcementRuntime.remainingTemporaryUnlockSeconds()) }

    LaunchedEffect(Unit) {
        while (true) {
            tempUnlockRemainingSec = AndroidEnforcementRuntime.remainingTemporaryUnlockSeconds()
            delay(1000L)
        }
    }

    fun refreshAll() {
        scope.launch {
            health = authority.getDeviceEnforcementHealth()
            when (val ov = authority.rewards.getParentOverviewMetrics(parentContext)) {
                is DomainResult.Success -> overview = ov.value
                is DomainResult.Failure -> feedback = ov.error.message
            }
            when (val pend = authority.rewards.listPendingRedemptionsForParent(parentContext)) {
                is DomainResult.Success -> pendingRequests = pend.value
                is DomainResult.Failure -> feedback = pend.error.message
            }
            activeSessions = authority.playControl.listActiveSessions(parentContext.familyId)
            installedPacks = authority.contentInstaller.listInstalledPacks()
            when (val logs = authority.family.listAuditLogs(parentContext, limit = 25)) {
                is DomainResult.Success -> auditEntries = logs.value
                is DomainResult.Failure -> feedback = logs.error.message
            }
            val map = mutableMapOf<String, ChildProgressOverview>()
            val diffMap = mutableMapOf<String, Set<Difficulty>>()
            val gateMap = mutableMapOf<String, Int>()
            authority.family.listChildren(parentContext.familyId).forEach { c ->
                when (val p = authority.skills.getChildProgressOverview(parentContext.familyId, c.id)) {
                    is DomainResult.Success -> map[c.id] = p.value
                    is DomainResult.Failure -> Unit
                }
                diffMap[c.id] = authority.family.getChildAllowedDifficulties(parentContext.familyId, c.id).toSet()
                gateMap[c.id] = authority.family.getRequiredWorldsPerLevel(parentContext.familyId, c.id)
            }
            childProgressMap = map
            childDifficultiesMap = diffMap
            childWorldsGateMap = gateMap
            childHorizons = authority.contentSync.getChildrenLevelHorizons(parentContext.familyId, levelsAhead = 4)
        }
    }

    LaunchedEffect(selectedTab, children.size) { refreshAll() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(tokens.backgroundHex))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Parent Control Center",
                fontSize = tokens.headlineFontSizeSp.sp,
                fontWeight = FontWeight.Bold,
                color = Color(tokens.textPrimaryHex)
            )
            OutlinedButton(onClick = onExitParentMode) { Text("Lock & Exit") }
        }

        val tabTitles = listOf(
            "Overview",
            "Children (${children.size})",
            "Approvals (${pendingRequests.size})",
            "Audit Log"
        )
        TabRow(selectedTabIndex = selectedTab) {
            tabTitles.forEachIndexed { index, label ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(label, fontSize = 12.sp) }
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (feedback != null) {
                Text(text = feedback!!, color = Color(tokens.accentHex), fontWeight = FontWeight.SemiBold)
            }

            when (selectedTab) {
                0 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Family Learning & Token Summary", fontWeight = FontWeight.Bold)
                            Text("Children Profiles: ${overview?.childrenCount ?: children.size}")
                            Text("Educational Games Passed: ${overview?.totalGamesPassed ?: 0}")
                            Text("Skills Tracked: ${overview?.totalSkillsTracked ?: 0} · Mastered: ${overview?.totalSkillsMastered ?: 0}")
                            Text("Tokens Earned: ${overview?.totalTokensEarned ?: 0} · Redeemed: ${overview?.totalTokensRedeemed ?: 0} · Pending: ${overview?.totalTokensPending ?: 0}")
                            Text("Pending Reward Approvals: ${overview?.pendingApprovalRequestsCount ?: 0}")
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Refresh Levels & Challenges (GitHub)", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Fetches new challenges from GitHub ($githubRepo @ $githubBranch) and automatically adds the next 4 levels ahead of where each child stands.",
                                fontSize = 12.sp,
                                color = Color(tokens.textSecondaryHex)
                            )
                            childHorizons.forEach { h ->
                                Text(
                                    text = "• ${h.childName} (Lv.${h.currentLevel}) — Ready up to Lv.${h.highestInstalledLevel} · Next target: Lv.${h.nextTargetStartLevel}–${h.nextTargetEndLevel}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = githubRepo,
                                    onValueChange = { githubRepo = it },
                                    label = { Text("GitHub Repo") },
                                    singleLine = true,
                                    modifier = Modifier.weight(2f)
                                )
                                OutlinedTextField(
                                    value = githubBranch,
                                    onValueChange = { githubBranch = it },
                                    label = { Text("Branch") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Button(
                                enabled = !isRefreshingLevels,
                                onClick = {
                                    isRefreshingLevels = true
                                    feedback = "Refreshing levels & challenges from GitHub..."
                                    scope.launch {
                                        when (val res = authority.contentSync.refreshFromGitHubAndExpandLevels(
                                            parentContext = parentContext,
                                            repository = githubRepo,
                                            branch = githubBranch,
                                            levelsAhead = 4
                                        )) {
                                            is DomainResult.Success -> {
                                                lastRefreshReport = res.value
                                                feedback = res.value.statusMessage
                                                refreshAll()
                                            }
                                            is DomainResult.Failure -> {
                                                feedback = res.error.message
                                            }
                                        }
                                        isRefreshingLevels = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isRefreshingLevels) "Refreshing from GitHub..." else "Refresh Levels & Challenges (+4 Levels)")
                            }
                            lastRefreshReport?.let { rep ->
                                Text(
                                    text = "Added ${rep.newChallengesAdded} challenges · Total: ${rep.totalChallengesNow} challenges (${rep.totalQuestionsNow} questions)",
                                    fontSize = 12.sp,
                                    color = Color(tokens.accentHex),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("PlayControl Device Enforcement", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Status: ${health?.status?.name ?: "NOT_CONNECTED"} (Hardware Verified: ${health?.hardwareVerified ?: false})",
                                color = Color(tokens.dangerHex),
                                fontWeight = FontWeight.SemiBold
                            )
                            if (!health?.missingPermissions.isNullOrEmpty()) {
                                Text("Missing OS Permissions: ${health?.missingPermissions?.joinToString(", ")}")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }) { Text("Grant Usage Access") }
                                    OutlinedButton(onClick = {
                                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    }) { Text("Grant Overlay") }
                                }
                            }
                            if (activeSessions.isNotEmpty()) {
                                Text("Active Gaming Sessions (${activeSessions.size})", fontWeight = FontWeight.SemiBold)
                                activeSessions.forEach { sess ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${sess.childName}: ${sess.appName} (${sess.authorizedMinutes}m)")
                                        OutlinedButton(onClick = {
                                            scope.launch {
                                                authority.playControl.revokeActiveSession(parentContext, sess.sessionId, uuidGen.newUuid())
                                                feedback = "Revoked ${sess.appName} session & settled tokens."
                                                refreshAll()
                                            }
                                        }) { Text("Revoke") }
                                    }
                                }
                            }
                            Text("Temporary Unlock Lift (Auto-Relock)", fontWeight = FontWeight.SemiBold)
                            if (tempUnlockRemainingSec > 0) {
                                val mins = tempUnlockRemainingSec / 60
                                val secs = tempUnlockRemainingSec % 60
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Unlocked · Auto-locks in %02d:%02d".format(mins, secs),
                                        color = Color(tokens.accentHex),
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedButton(onClick = {
                                        AndroidEnforcementRuntime.endTemporaryUnlock()
                                        tempUnlockRemainingSec = 0
                                        feedback = "Apps locked again immediately."
                                    }) { Text("Lock Now") }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(15, 30, 60).forEach { preset ->
                                        FilterChip(
                                            selected = tempUnlockMinutesText == "$preset",
                                            onClick = { tempUnlockMinutesText = "$preset" },
                                            label = { Text("${preset}m") }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = tempUnlockMinutesText,
                                        onValueChange = { tempUnlockMinutesText = it.filter(Char::isDigit).take(3) },
                                        label = { Text("Minutes") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(onClick = {
                                        val mins = tempUnlockMinutesText.toIntOrNull()
                                        if (mins == null || mins < 1 || mins > 240) {
                                            feedback = "Enter a number between 1 and 240 minutes."
                                        } else {
                                            AndroidEnforcementRuntime.startTemporaryUnlock(mins)
                                            tempUnlockRemainingSec = AndroidEnforcementRuntime.remainingTemporaryUnlockSeconds()
                                            feedback = "Lock lifted for $mins min — apps will automatically re-lock when time ends."
                                        }
                                    }) {
                                        Text("Lift Lock")
                                    }
                                }
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        when (val res = authority.playControl.activateEmergencyLockWithCascade(
                                            parentContext = parentContext,
                                            scope = EmergencyLockScope.FAMILY,
                                            childId = null,
                                            reason = "Activated from Parent Overview",
                                            operationId = uuidGen.newUuid()
                                        )) {
                                            is DomainResult.Success -> {
                                                feedback = "Family Emergency Lock activated, active sessions revoked & audited."
                                                refreshAll()
                                            }
                                            is DomainResult.Failure -> feedback = res.error.message
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(tokens.dangerHex))
                            ) {
                                Text("Activate Family Emergency Lock")
                            }
                            OutlinedButton(onClick = {
                                when (val sum = authority.notifications.generateWeeklyParentSummary(parentContext)) {
                                    is DomainResult.Success -> feedback = "${sum.value.title}: ${sum.value.body}"
                                    is DomainResult.Failure -> feedback = sum.error.message
                                }
                            }) {
                                Text("Generate Weekly Learning Summary")
                            }
                        }
                    }
                }

                1 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Create Child Profile (Lock-by-Default)", fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = childName,
                                onValueChange = { childName = it },
                                label = { Text("Child Nickname") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = birthYear,
                                    onValueChange = { birthYear = it.filter(Char::isDigit).take(4) },
                                    label = { Text("Birth Year") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = gradeLevel,
                                    onValueChange = { gradeLevel = it },
                                    label = { Text("Grade") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AgeGroup.entries.filter { it != AgeGroup.EXPLORER_4_6 }.forEach { group ->
                                    FilterChip(
                                        selected = selectedAgeGroup == group,
                                        onClick = { selectedAgeGroup = group },
                                        label = { Text(SkillQuestDesignTokens.forAgeGroup(group).label.substringBefore(" ")) }
                                    )
                                }
                            }
                            Text("Challenge Levels Presented to Child", fontSize = 13.sp, color = Color(tokens.textSecondaryHex))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD).forEach { diff ->
                                    val isOn = diff in newChildDifficulties
                                    FilterChip(
                                        selected = isOn,
                                        onClick = {
                                            newChildDifficulties = if (isOn) {
                                                if (newChildDifficulties.size > 1) newChildDifficulties - diff else newChildDifficulties
                                            } else {
                                                newChildDifficulties + diff
                                            }
                                        },
                                        label = { Text(diff.name) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    val yr = birthYear.toIntOrNull() ?: 2018
                                    when (val res = authority.family.createChild(
                                        parentContext = parentContext,
                                        displayName = childName,
                                        birthYear = yr,
                                        ageGroup = selectedAgeGroup,
                                        gradeLevel = gradeLevel
                                    )) {
                                        is DomainResult.Success -> {
                                            authority.rewards.seedDefaultRewardsCatalogForChild(parentContext, res.value.id)
                                            authority.family.setChildAllowedDifficulties(
                                                parentContext = parentContext,
                                                childId = res.value.id,
                                                difficulties = newChildDifficulties.toList()
                                            )
                                            childName = ""
                                            feedback = "Created ${res.value.displayName} with selected challenge levels & rewards catalog."
                                            onChildrenChanged()
                                            refreshAll()
                                        }
                                        is DomainResult.Failure -> feedback = res.error.message
                                    }
                                }
                            ) {
                                Text("Add Child Profile")
                            }
                        }
                    }

                    children.forEach { child ->
                        val prog = childProgressMap[child.id]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "${child.displayName} · ${child.ageGroup.name} · Grade ${child.gradeLevel}",
                                    fontWeight = FontWeight.Bold
                                )
                                val lvl = prog?.gameLevel ?: child.gameLevel
                                val lvlLabel = if (lvl == 0L) "Starter" else "Lv.$lvl"
                                Text(
                                    text = "Adventure $lvlLabel (${prog?.lifetimeEarnedTokens ?: child.gameXp} lifetime tokens · Worlds ${prog?.completedWorldsForNextLevel ?: 0}/${prog?.requiredWorldsForNextLevel ?: 3}) · Games Passed: ${prog?.totalGamesPassed ?: 0}",
                                    color = Color(tokens.textSecondaryHex)
                                )
                                Text(
                                    text = "Academic Skills (Independent): ${prog?.skillsAssessmentReadyCount ?: 0} Assessment-Ready · ${prog?.skillsInProgressCount ?: 0} In Progress · ${prog?.skillsNeedingRevisionCount ?: 0} Needs Revision",
                                    fontSize = 13.sp,
                                    color = Color(tokens.accentHex)
                                )
                                val currentDiffs = childDifficultiesMap[child.id] ?: setOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD)
                                Text("Challenge Levels Shown:", fontSize = 12.sp, color = Color(tokens.textSecondaryHex))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(Difficulty.EASY, Difficulty.MEDIUM, Difficulty.HARD).forEach { diff ->
                                        val isOn = diff in currentDiffs
                                        FilterChip(
                                            selected = isOn,
                                            onClick = {
                                                val updatedSet = if (isOn) currentDiffs - diff else currentDiffs + diff
                                                if (updatedSet.isEmpty()) {
                                                    feedback = "At least one challenge level must remain enabled."
                                                } else {
                                                    when (val r = authority.family.setChildAllowedDifficulties(parentContext, child.id, updatedSet.toList())) {
                                                        is DomainResult.Success -> {
                                                            feedback = "Updated ${child.displayName}'s challenge levels: ${r.value.joinToString { it.name }}"
                                                            refreshAll()
                                                        }
                                                        is DomainResult.Failure -> feedback = r.error.message
                                                    }
                                                }
                                            },
                                            label = { Text(diff.name) }
                                        )
                                    }
                                }
                                val activeGate = childWorldsGateMap[child.id] ?: 3
                                Text("Worlds Required to Level Up:", fontSize = 12.sp, color = Color(tokens.textSecondaryHex))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(3, 4, 5).forEach { count ->
                                        FilterChip(
                                            selected = activeGate == count,
                                            onClick = {
                                                when (val r = authority.family.setRequiredWorldsPerLevel(parentContext, child.id, count)) {
                                                    is DomainResult.Success -> {
                                                        feedback = "Set ${child.displayName}'s level-up gate to ${r.value} worlds."
                                                        refreshAll()
                                                    }
                                                    is DomainResult.Failure -> feedback = r.error.message
                                                }
                                            },
                                            label = { Text(if (count == 5) "All 5" else "$count Worlds") }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                when (val tx = authority.tokens.adjustTokensByParent(
                                                    parentContext = parentContext,
                                                    childId = child.id,
                                                    direction = TransactionDirection.CREDIT,
                                                    amount = 5L,
                                                    note = "Parent homework/bonus award",
                                                    operationId = uuidGen.newUuid()
                                                )) {
                                                    is DomainResult.Success -> {
                                                        feedback = "Credited +5 tokens to ${child.displayName} (Available: ${tx.value.availableAfter})"
                                                        refreshAll()
                                                    }
                                                    is DomainResult.Failure -> feedback = tx.error.message
                                                }
                                            }
                                        }
                                    ) {
                                        Text("+5 Homework Tokens")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Custom Family Reward Builder
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Create Family Reward", fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = newRewardTitle,
                                onValueChange = { newRewardTitle = it },
                                label = { Text("Reward Title (e.g. Trip to Science Museum)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = newRewardCost,
                                onValueChange = { newRewardCost = it.filter(Char::isDigit).take(4) },
                                label = { Text("Token Cost") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    val cost = newRewardCost.toLongOrNull() ?: 0L
                                    when (val res = authority.rewards.createCustomFamilyReward(
                                        parentContext = parentContext,
                                        title = newRewardTitle,
                                        tokenCost = cost
                                    )) {
                                        is DomainResult.Success -> {
                                            newRewardTitle = ""
                                            feedback = "Added family reward to Rewards Store."
                                            refreshAll()
                                        }
                                        is DomainResult.Failure -> feedback = res.error.message
                                    }
                                }
                            ) {
                                Text("Add Family Reward")
                            }
                        }
                    }

                    // Pending Approval Queue
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Pending Redemption Requests (${pendingRequests.size})", fontWeight = FontWeight.Bold)
                            if (pendingRequests.isEmpty()) {
                                Text("No pending requests right now.", color = Color(tokens.textSecondaryHex))
                            } else {
                                pendingRequests.forEach { req ->
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = Color(tokens.backgroundHex)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "${req.childName ?: "Child"} requested '${req.rewardTitle}' (${req.tokenCost} tokens reserved)",
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            val res = if (req.rewardType == "APP_TIME") {
                                                                authority.playControl.approveAppTimeRedemption(
                                                                    parentContext = parentContext,
                                                                    requestId = req.requestId,
                                                                    operationId = uuidGen.newUuid()
                                                                )
                                                            } else {
                                                                authority.rewards.approveAndFulfillCustomRedemption(
                                                                    parentContext = parentContext,
                                                                    requestId = req.requestId,
                                                                    operationId = uuidGen.newUuid()
                                                                )
                                                            }
                                                            when (res) {
                                                                is DomainResult.Success -> {
                                                                    feedback = "Approved '${req.rewardTitle}'."
                                                                    refreshAll()
                                                                }
                                                                is DomainResult.Failure -> feedback = res.error.message
                                                            }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(tokens.successHex))
                                                ) {
                                                    Text(if (req.rewardType == "APP_TIME") "Approve Grant" else "Approve & Fulfill")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        scope.launch {
                                                            when (val res = authority.rewards.rejectRedemptionByParent(
                                                                parentContext = parentContext,
                                                                requestId = req.requestId,
                                                                reason = "Declined by parent",
                                                                operationId = uuidGen.newUuid()
                                                            )) {
                                                                is DomainResult.Success -> {
                                                                    feedback = "Rejected request & refunded ${req.tokenCost} tokens to child."
                                                                    refreshAll()
                                                                }
                                                                is DomainResult.Failure -> feedback = res.error.message
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Text("Reject & Refund")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Content Packs & Rollback", fontWeight = FontWeight.Bold)
                            installedPacks.forEach { p ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${p.packKey} v${p.version} (${p.status})")
                                    if (p.status == "ACTIVE") {
                                        OutlinedButton(onClick = {
                                            when (val rb = authority.contentInstaller.rollbackPack(p.packKey)) {
                                                is DomainResult.Success -> {
                                                    feedback = "Rolled back ${rb.value.packKey} to v${rb.value.version}."
                                                    refreshAll()
                                                }
                                                is DomainResult.Failure -> feedback = rb.error.message
                                            }
                                        }) { Text("Rollback") }
                                    }
                                }
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(tokens.surfaceHex)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Immutable Local Audit Trail (${auditEntries.size} entries)", fontWeight = FontWeight.Bold)
                            auditEntries.forEach { entry ->
                                Text(
                                    text = "• [${entry.action}] by ${entry.actor} on ${entry.resourceType} (${entry.createdAt})",
                                    fontSize = 12.sp,
                                    color = Color(tokens.textSecondaryHex)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
