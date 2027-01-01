package com.ryanbond.tuner212.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ryanbond.tuner212.TuneUiState
import com.ryanbond.tuner212.data.AppTab
import com.ryanbond.tuner212.data.CarbType
import com.ryanbond.tuner212.data.TuneSettings
import com.ryanbond.tuner212.data.LearnPhase
import com.ryanbond.tuner212.data.WizardStep
import com.ryanbond.tuner212.ui.theme.Amber
import com.ryanbond.tuner212.dsp.guide.CarbGuideAdvisor
import com.ryanbond.tuner212.dsp.guide.JetAdvisor
import com.ryanbond.tuner212.dsp.guide.JetScale
import com.ryanbond.tuner212.dsp.guide.MixtureDirection
import com.ryanbond.tuner212.dsp.guide.MixtureScrewKind
import com.ryanbond.tuner212.ui.theme.Bg
import com.ryanbond.tuner212.ui.theme.Danger
import com.ryanbond.tuner212.ui.theme.Mint
import com.ryanbond.tuner212.ui.theme.Muted
import com.ryanbond.tuner212.ui.theme.Surface
import com.ryanbond.tuner212.ui.theme.tunerButtonColors
import com.ryanbond.tuner212.ui.theme.tunerOutlinedButtonColors
import com.ryanbond.tuner212.dsp.EngineMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.ryanbond.tuner212.ui.theme.tunerTextButtonColors

@Composable
fun TunerRoot(
    state: TuneUiState,
    onStartStop: () -> Unit,
    onRequestPermission: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onSelectTab: (AppTab) -> Unit,
    onSettings: (TuneSettings) -> Unit,
    onWizard: (WizardStep?, Double?) -> Unit,
    onRecordWizardSample: () -> Unit,
    onSaveSessionNote: (String) -> Unit,
    onClearLog: () -> Unit,
    onSelectSession: (String?) -> Unit,
    onMixtureAtLimit: (Boolean) -> Unit,
    onStartDirectionLearn: () -> Unit,
    onConfirmLearnTurn: (Int) -> Unit,
    onConfirmUserTurn: (Int) -> Unit,
    onCameraMeasuredTurn: (Double, Float) -> Unit,
    onLogJetChange: (String) -> Unit,
    onOpenFeedback: () -> Unit = {},
    onOpenCrashFeedback: () -> Unit = {},
    onDismissCrashPrompt: () -> Unit = {},
    onOpenTrainingConsent: () -> Unit = {},
    onDismissTrainingPrompt: () -> Unit = {},
    onTrainingConsentChange: (com.ryanbond.tuner212.dsp.training.TrainingConsent) -> Unit = {},
    onOpenTrainingReview: () -> Unit = {},
    onOpenTrainingContributions: () -> Unit = {},
    onSaveTrainingClip: () -> Unit = {},
    onTrainingMark: (String, Float, Float, ByteArray, Int, Int) -> Unit = { _, _, _, _, _, _ -> },
    onTrainingOutline: (ByteArray, Int, Int, List<Triple<String, Float, Float>>) -> Unit = { _, _, _, _ -> },
) {
    if (state.pendingTrainingPrompt) {
        AlertDialog(
            onDismissRequest = onDismissTrainingPrompt,
            title = { Text("Help improve 212 Tuner?") },
            text = {
                Text("Closed-test builds can optionally share short engine clips and marked carb photos to train better RPM and screw detection. This is off by default. You can review every item before it uploads.")
            },
            confirmButton = {
                TextButton(onClick = onOpenTrainingConsent, colors = tunerTextButtonColors()) { Text("Review and choose") }
            },
            dismissButton = {
                TextButton(onClick = onDismissTrainingPrompt, colors = tunerTextButtonColors()) { Text("Not now") }
            },
        )
    }
    if (state.pendingCrashPrompt) {
        AlertDialog(
            onDismissRequest = onDismissCrashPrompt,
            title = { Text("212 Tuner closed unexpectedly") },
            text = {
                Text("The last crash was saved on this phone. You can open a feedback email with the stack trace, or dismiss and report later from Setup.")
            },
            confirmButton = {
                TextButton(onClick = onOpenCrashFeedback, colors = tunerTextButtonColors()) { Text("Report a bug") }
            },
            dismissButton = {
                TextButton(onClick = onDismissCrashPrompt, colors = tunerTextButtonColors()) { Text("Not now") }
            },
        )
    }
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Surface) {
                NavigationBarItem(
                    selected = state.tab == AppTab.LIVE,
                    onClick = { onSelectTab(AppTab.LIVE) },
                    icon = { Icon(Icons.Filled.Speed, contentDescription = null) },
                    label = { Text("Live") },
                )
                NavigationBarItem(
                    selected = state.tab == AppTab.TUNE,
                    onClick = { onSelectTab(AppTab.TUNE) },
                    icon = { Icon(Icons.Filled.Build, contentDescription = null) },
                    label = { Text("Tune") },
                )
                NavigationBarItem(
                    selected = state.tab == AppTab.CAMERA,
                    onClick = { onSelectTab(AppTab.CAMERA) },
                    icon = { Icon(Icons.Filled.PhotoCamera, contentDescription = null) },
                    label = { Text("Cam") },
                )
                NavigationBarItem(
                    selected = state.tab == AppTab.LOG,
                    onClick = { onSelectTab(AppTab.LOG) },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text("Log") },
                )
                NavigationBarItem(
                    selected = state.tab == AppTab.SETUP,
                    onClick = { onSelectTab(AppTab.SETUP) },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("Setup") },
                )
            }
        },
    ) { padding ->
        val cameraTab = state.tab == AppTab.CAMERA
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (cameraTab) {
                        Modifier.padding(bottom = padding.calculateBottomPadding())
                    } else {
                        Modifier.padding(padding)
                    },
                )
                .background(if (cameraTab) Color.Black else Bg),
        ) {
            when (state.tab) {
                AppTab.LIVE -> LiveScreen(
                    state,
                    onStartStop,
                    onRequestPermission,
                    onSaveSessionNote,
                    onSaveTrainingClip,
                    onOpenTrainingReview,
                )
                AppTab.TUNE -> TuneScreen(
                    state,
                    onStartStop,
                    onWizard,
                    onRecordWizardSample,
                    onSettings,
                    onStartDirectionLearn,
                    onConfirmLearnTurn,
                    onLogJetChange,
                )
                AppTab.CAMERA -> CameraGuideScreen(
                    state,
                    onStartStop,
                    onRequestCameraPermission,
                    onMixtureAtLimit,
                    onStartDirectionLearn,
                    onConfirmLearnTurn,
                    onConfirmUserTurn,
                    onCameraMeasuredTurn,
                    onLogJetChange,
                    onTrainingMark,
                    onTrainingOutline,
                )
                AppTab.LOG -> LogScreen(state, onClearLog, onSelectSession)
                AppTab.SETUP -> SetupScreen(
                    state,
                    onSettings,
                    onRequestPermission,
                    onRequestCameraPermission,
                    onOpenFeedback,
                    onOpenTrainingConsent,
                    onTrainingConsentChange,
                    onOpenTrainingReview,
                    onOpenTrainingContributions,
                )
            }
        }
    }
}

@Composable
private fun LiveScreen(
    state: TuneUiState,
    onStartStop: () -> Unit,
    onRequestPermission: () -> Unit,
    onSaveSessionNote: (String) -> Unit,
    onSaveTrainingClip: () -> Unit = {},
    onOpenTrainingReview: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Live", color = Amber, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        Text("Hold the phone near the muffler.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        val rpmText = state.rpm?.roundToInt()?.toString() ?: "----"
        Text(rpmText, fontSize = 92.sp, fontWeight = FontWeight.Black, color = if (state.locked) Amber else Muted)
        Text("RPM", color = Muted, fontSize = 20.sp)
        Spacer(Modifier.height(8.dp))
        StabilityBanner(state)
        val pendingReview = state.trainingItems.count { it.status == "pending_review" }
        if (state.trainingConsent.optedIn && state.trainingConsent.reviewBeforeUpload && pendingReview > 0) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenTrainingReview, modifier = Modifier.fillMaxWidth(), colors = tunerOutlinedButtonColors()) {
                Text("$pendingReview clip(s) waiting for review")
            }
        }
        Spacer(Modifier.height(8.dp))
        RpmGraph(state.graph, state.settings.minRpm, state.settings.maxRpm)
        Spacer(Modifier.height(8.dp))
        WhyTap(HealthyAcoustics.liveHint)
        DetailsBlock(
            listOfNotNull(
                state.firingHz?.let { String.format(Locale.US, "%.1f Hz firing", it) },
                if (state.settings.engineMode == EngineMode.FOUR_STROKE) "4-stroke, RPM = Hz × 120" else "2-stroke, RPM = Hz × 60",
                if (state.stabilityLabel == "Collecting") null else "Stability score ${state.stabilityScore}",
            ),
        )
        state.error?.let { Text(it, color = Danger, modifier = Modifier.padding(top = 8.dp)) }
        if (!state.micGranted && !state.settings.demoMode) {
            OutlinedButton(onClick = onRequestPermission, modifier = Modifier.padding(top = 8.dp), colors = tunerOutlinedButtonColors()) {
                Text("Grant microphone")
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onStartStop,
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp),
                colors = tunerButtonColors(
                    containerColor = if (state.listening) Danger else Amber,
                    contentColor = if (state.listening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(if (state.listening) "STOP" else "LISTEN", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onSaveSessionNote("Manual snapshot") },
                modifier = Modifier.height(64.dp),
                enabled = state.rpm != null,
                colors = tunerOutlinedButtonColors(),
            ) { Text("Log") }
        }
        if (state.trainingConsent.optedIn) {
            OutlinedButton(
                onClick = onSaveTrainingClip,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                enabled = state.listening && !state.settings.demoMode,
                colors = tunerOutlinedButtonColors(),
            ) { Text("Save 8s training clip") }
        }
    }
}

@Composable
private fun StabilityBanner(state: TuneUiState) {
    val color = when {
        state.stabilityScore >= 80 -> Mint
        state.stabilityScore >= 55 -> Amber
        else -> Danger
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(12.dp),
    ) {
        Text(state.stabilityLabel, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(state.stabilityHint, color = Muted)
        WhyTap("${HealthyAcoustics.leanHint} ${HealthyAcoustics.richHint}")
    }
}

@Composable
private fun TuneScreen(
    state: TuneUiState,
    onStartStop: () -> Unit,
    onWizard: (WizardStep?, Double?) -> Unit,
    onRecordWizardSample: () -> Unit,
    onSettings: (TuneSettings) -> Unit,
    onStartDirectionLearn: () -> Unit,
    onConfirmLearnTurn: (Int) -> Unit,
    onLogJetChange: (String) -> Unit,
) {
    val steps = wizardSteps(state.settings.carbType)
    val step = if (state.wizardStep in steps) state.wizardStep else steps.first()
    val index = steps.indexOf(step).coerceAtLeast(0)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text("Guided carb tune", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Amber)
        Text("Step ${index + 1} of ${steps.size}", color = Muted)
        Spacer(Modifier.height(8.dp))
        Text(stepTitle(step), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        WhyTap(stepBody(step, state))
        Spacer(Modifier.height(12.dp))
        Text(
            "${state.rpm?.roundToInt() ?: "----"} RPM    ${state.stabilityLabel}",
            color = Amber,
            fontSize = 18.sp,
        )
        DetailsBlock(listOf("Stability score ${state.stabilityScore}"))
        if (!state.listening) {
            Button(onClick = onStartStop, modifier = Modifier.padding(top = 8.dp), colors = tunerButtonColors()) { Text("Start listening") }
        }
        if (step == WizardStep.CARB_ID) {
            Spacer(Modifier.height(8.dp))
            CarbType.entries.forEach { type ->
                FilterChip(
                    selected = state.settings.carbType == type,
                    onClick = { onSettings(state.settings.copy(carbType = type)) },
                    label = { Text(carbLabel(type)) },
                    modifier = Modifier.padding(end = 8.dp, bottom = 4.dp),
                )
            }
            if (state.settings.carbType != CarbType.NO_MIXTURE_SCREW) {
                Spacer(Modifier.height(8.dp))
                Text("Mixture screw type", fontWeight = FontWeight.Bold)
                MixtureScrewKind.entries.forEach { kind ->
                    FilterChip(
                        selected = state.settings.mixtureScrewKind == kind,
                        onClick = { onSettings(state.settings.copy(mixtureScrewKind = kind, learnedClockwiseLeans = null)) },
                        label = { Text(screwKindLabel(kind)) },
                    )
                }
            }
        }
        if (step == WizardStep.DIRECTION_LEARN) {
            Spacer(Modifier.height(8.dp))
            Text(directionStatus(state), color = Mint)
            if (state.learnNote.isNotBlank()) Text(state.learnNote, color = Amber)
            if (state.learnPhase == LearnPhase.IDLE || state.learnPhase == LearnPhase.DONE) {
                Button(onClick = onStartDirectionLearn, colors = tunerButtonColors()) { Text("Start 1/8-turn learn") }
            }
            if (state.learnPhase == LearnPhase.WAIT_CLOCKWISE) {
                Button(onClick = { onConfirmLearnTurn(1) }, colors = tunerButtonColors()) { Text("I turned it 1/8 CW") }
            }
            if (state.learnPhase == LearnPhase.WAIT_COUNTERCLOCKWISE) {
                Button(onClick = { onConfirmLearnTurn(-1) }, colors = tunerButtonColors()) { Text("I turned it 1/8 CCW") }
            }
        }
        if (step == WizardStep.MIXTURE_SWEEP) {
            Spacer(Modifier.height(8.dp))
            Text("Screw position: ${formatTurns(state.wizardTurns)} from start", color = Mint)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onWizard(null, state.wizardTurns - 0.125) }, colors = tunerOutlinedButtonColors()) { Text("− 1/8") }
                OutlinedButton(onClick = { onWizard(null, state.wizardTurns + 0.125) }, colors = tunerOutlinedButtonColors()) { Text("+ 1/8") }
            }
            Button(
                onClick = onRecordWizardSample,
                enabled = !state.recordingSample,
                modifier = Modifier.padding(top = 8.dp),
                colors = tunerButtonColors(),
            ) { Text(if (state.recordingSample) "Recording…" else "Record 5 s at this setting") }
            if (state.wizardNote.isNotBlank()) Text(state.wizardNote, color = Muted)
            state.wizardSamples.forEach { sample ->
                Text(
                    "${formatTurns(sample.turnsFromStart)}  →  ${sample.meanRpm.roundToInt()} RPM   ${sample.stabilityScore} ${sample.label}",
                    color = Muted,
                )
            }
            bestSampleHint(state)?.let { Text(it, color = Mint, modifier = Modifier.padding(top = 8.dp)) }
        }
        if (step == WizardStep.JETTING || step == WizardStep.WOT_CHECK || step == WizardStep.DONE) {
            val advice = CarbGuideAdvisor.advise(state.toGuideInputs())
            if (advice.bowl.show) {
                Spacer(Modifier.height(8.dp))
                Text(advice.bowl.headline, color = Amber, fontWeight = FontWeight.Bold)
                Text(advice.bowl.jetSummary, color = Mint, fontWeight = FontWeight.Bold)
                Text(advice.bowl.detail, color = Muted)
                Text(advice.bowl.safety, color = Muted, fontSize = 12.sp)
                JetChangeFields(state, onLogJetChange)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = { if (index > 0) onWizard(steps[index - 1], null) },
                enabled = index > 0,
                colors = tunerOutlinedButtonColors(),
            ) { Text("Back") }
            Button(
                onClick = {
                    val next = steps.getOrNull(index + 1) ?: WizardStep.DONE
                    onWizard(next, null)
                },
            colors = tunerButtonColors(),
            ) { Text(if (index == steps.lastIndex) "Finish" else "Next") }
        }
    }
}

@Composable
private fun LogScreen(
    state: TuneUiState,
    onClearLog: () -> Unit,
    onSelectSession: (String?) -> Unit,
) {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Session log", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Amber)
            OutlinedButton(onClick = onClearLog, colors = tunerOutlinedButtonColors()) { Text("Clear") }
        }
        if (state.sessions.isEmpty()) {
            Text("No readings yet. Start listening and tap Log, or record wizard samples.", color = Muted)
        }
        state.sessions.forEach { session ->
            val selected = session.id == state.selectedSessionId
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .background(if (selected) Surface else Bg)
                    .padding(8.dp),
            ) {
                OutlinedButton(onClick = { onSelectSession(if (selected) null else session.id) }, colors = tunerOutlinedButtonColors()) {
                    Text("${session.title}  ·  ${session.readings.size} readings")
                }
                if (selected) {
                    session.readings.forEach { r ->
                        Text(
                            "${fmt.format(Date(r.timestampMs))}   ${r.rpm?.roundToInt() ?: "----"} RPM   ${r.stabilityScore} ${r.stabilityLabel}   ${r.note}",
                            color = Muted,
                            fontSize = 13.sp,
                        )
                    }
                    session.jetChanges.forEach { j ->
                        Text(
                            "Jet ${j.fromLabel} → ${j.toLabel}: before ${j.rpmBefore?.roundToInt() ?: "----"} RPM / ${j.stabilityBefore}" +
                                "   after ${j.rpmAfter?.roundToInt() ?: "----"} RPM / ${j.stabilityAfter ?: "—"}",
                            color = Mint,
                            fontSize = 13.sp,
                        )
                    }
                    session.turns.forEach { t ->
                        val dir = if (t.clockwiseEighths >= 0) "CW" else "CCW"
                        Text(
                            "Turn ${"%.2f".format(kotlin.math.abs(t.clockwiseEighths))} eighths $dir (${t.source}): " +
                                "${t.rpmBefore?.roundToInt() ?: "----"}→${t.rpmAfter?.roundToInt() ?: "----"} RPM",
                            color = Muted,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupScreen(
    state: TuneUiState,
    onSettings: (TuneSettings) -> Unit,
    onRequestPermission: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenTrainingConsent: () -> Unit,
    onTrainingConsentChange: (com.ryanbond.tuner212.dsp.training.TrainingConsent) -> Unit,
    onOpenTrainingReview: () -> Unit,
    onOpenTrainingContributions: () -> Unit,
) {
    val s = state.settings
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text("Setup", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Amber)
        Text("212 Tuner  ·  for Predator 212 and clone engines", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(12.dp))
        Text("Engine type", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = s.engineMode == EngineMode.FOUR_STROKE,
                onClick = { onSettings(s.copy(engineMode = EngineMode.FOUR_STROKE)) },
                label = { Text("4-stroke (212)") },
            )
            FilterChip(
                selected = s.engineMode == EngineMode.TWO_STROKE,
                onClick = { onSettings(s.copy(engineMode = EngineMode.TWO_STROKE)) },
                label = { Text("2-stroke") },
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("Expected RPM range  ${s.minRpm.roundToInt()} – ${s.maxRpm.roundToInt()}", fontWeight = FontWeight.Bold)
        WhyTap("A tight range prevents octave errors. Stock governed 212: about 1200–4200.")
        Text("Min RPM")
        Slider(value = s.minRpm, onValueChange = { onSettings(s.copy(minRpm = it)) }, valueRange = 800f..3000f)
        Text("Max RPM")
        Slider(value = s.maxRpm, onValueChange = { onSettings(s.copy(maxRpm = it)) }, valueRange = 2500f..7500f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onSettings(s.copy(minRpm = 1200f, maxRpm = 4200f, governedWotRpm = 3600f)) }, colors = tunerOutlinedButtonColors()) {
                Text("Stock 212")
            }
            OutlinedButton(onClick = { onSettings(s.copy(minRpm = 1200f, maxRpm = 7000f, governedWotRpm = 3600f)) }, colors = tunerOutlinedButtonColors()) {
                Text("Modified")
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Carburetor", fontWeight = FontWeight.Bold)
        CarbType.entries.forEach { type ->
            FilterChip(
                selected = s.carbType == type,
                onClick = { onSettings(s.copy(carbType = type)) },
                label = { Text(carbLabel(type)) },
            )
        }
        Spacer(Modifier.height(12.dp))
        CarbProfileFields(s, onSettings)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Demo signal", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Play a synthetic 1800 RPM 212 so you can try the UI without an engine.", color = Muted, fontSize = 13.sp)
            }
            Switch(checked = s.demoMode, onCheckedChange = { onSettings(s.copy(demoMode = it)) })
        }
        Spacer(Modifier.height(12.dp))
        Text("Microphone: ${if (state.micGranted) "granted" else "not granted"}", color = if (state.micGranted) Mint else Danger)
        if (!state.micGranted) {
            Button(onClick = onRequestPermission, colors = tunerButtonColors()) { Text("Request RECORD_AUDIO") }
        }
        Spacer(Modifier.height(8.dp))
        Text("Camera: ${if (state.cameraGranted) "granted" else "not granted"}", color = if (state.cameraGranted) Mint else Danger)
        if (!state.cameraGranted) {
            Button(onClick = onRequestCameraPermission, colors = tunerButtonColors()) { Text("Request CAMERA") }
        }
        WhyTap("Open Cam to mark the idle screw, mixture screw, and bowl. Circles follow those marks while RPM stays live.")
        Spacer(Modifier.height(16.dp))
        Text("Safety", fontWeight = FontWeight.Bold, color = Danger)
        WhyTap(SAFETY_TEXT)
        Spacer(Modifier.height(12.dp))
        Text("Healthy sound", fontWeight = FontWeight.Bold)
        WhyTap("${HealthyAcoustics.healthyHint} ${HealthyAcoustics.liveHint}")
        Spacer(Modifier.height(16.dp))
        Text("Help", fontWeight = FontWeight.Bold)
        WhyTap("Report a bug or send feedback opens your email app. Nothing is uploaded until you send the message.")
        Spacer(Modifier.height(8.dp))
        Button(onClick = onOpenFeedback, modifier = Modifier.fillMaxWidth(), colors = tunerButtonColors()) {
            Text("Report a bug / Send feedback")
        }
        Spacer(Modifier.height(16.dp))
        Text("Help improve 212 Tuner", fontWeight = FontWeight.Bold)
        WhyTap("Optional training data is off unless you opt in. Audio clips and marked carb photos can be reviewed before upload.")
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Contribute training data", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
            Switch(
                checked = state.trainingConsent.optedIn,
                onCheckedChange = { enabled ->
                    if (enabled) onOpenTrainingConsent()
                    else onTrainingConsentChange(state.trainingConsent.copy(optedIn = false))
                },
            )
        }
        if (state.trainingConsent.optedIn) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Review each item before upload", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                Switch(
                    checked = state.trainingConsent.reviewBeforeUpload,
                    onCheckedChange = { onTrainingConsentChange(state.trainingConsent.copy(reviewBeforeUpload = it)) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Allow cellular uploads", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
                Switch(
                    checked = state.trainingConsent.allowCellular,
                    onCheckedChange = { onTrainingConsentChange(state.trainingConsent.copy(allowCellular = it)) },
                )
            }
            val pendingReview = state.trainingItems.count { it.status == "pending_review" }
            OutlinedButton(
                onClick = onOpenTrainingReview,
                modifier = Modifier.fillMaxWidth(),
                colors = tunerOutlinedButtonColors(),
            ) {
                Text(
                    if (pendingReview == 0) "Review pending contributions"
                    else "Review $pendingReview waiting contribution(s)",
                )
            }
            OutlinedButton(
                onClick = onOpenTrainingContributions,
                modifier = Modifier.fillMaxWidth(),
                colors = tunerOutlinedButtonColors(),
            ) {
                Text("My contributions")
            }
        } else {
            OutlinedButton(
                onClick = onOpenTrainingConsent,
                modifier = Modifier.fillMaxWidth(),
                colors = tunerOutlinedButtonColors(),
            ) {
                Text("Read what opting in collects")
            }
        }
    }
}

private fun wizardSteps(carb: CarbType): List<WizardStep> {
    val mixture = carb != CarbType.NO_MIXTURE_SCREW
    return buildList {
        add(WizardStep.SAFETY)
        add(WizardStep.WARMUP)
        add(WizardStep.CARB_ID)
        if (mixture) add(WizardStep.DIRECTION_LEARN)
        add(WizardStep.IDLE_SPEED)
        if (mixture) {
            add(WizardStep.MIXTURE_SWEEP)
            add(WizardStep.LEAN_BEST)
        } else {
            add(WizardStep.JETTING)
        }
        add(WizardStep.RESET_IDLE)
        add(WizardStep.WOT_CHECK)
        add(WizardStep.DONE)
    }
}

private fun stepTitle(step: WizardStep) = when (step) {
    WizardStep.SAFETY -> "Safety first"
    WizardStep.WARMUP -> "Warm up the engine"
    WizardStep.CARB_ID -> "Identify the carburetor"
    WizardStep.DIRECTION_LEARN -> "Learn mixture-screw direction"
    WizardStep.IDLE_SPEED -> "Set the idle speed screw"
    WizardStep.MIXTURE_SWEEP -> "Sweep the idle mixture screw"
    WizardStep.LEAN_BEST -> "Lean-best idle, then richer"
    WizardStep.RESET_IDLE -> "Reset idle speed"
    WizardStep.WOT_CHECK -> "Governed WOT check"
    WizardStep.JETTING -> "Fixed jet / no mixture screw"
    WizardStep.DONE -> "Done"
}

private fun stepBody(step: WizardStep, state: TuneUiState) = when (step) {
    WizardStep.SAFETY -> SAFETY_TEXT
    WizardStep.WARMUP ->
        "Run the engine 3–5 minutes until the cylinder head is hot and idle stops changing. " +
            "A cold 212 often hunts even with a decent mixture. Keep the phone 30–50 cm from the muffler. " +
            HealthyAcoustics.healthyHint
    WizardStep.CARB_ID ->
        "Many stock carbs for Predator 212 and clone engines have a fixed main jet. EPA carbs often have the idle mixture screw snapped off or epoxied. " +
            "If you cannot turn a pilot/mixture screw, choose “No mixture screw” and the wizard will skip to jetting advice. " +
            "If a mixture screw is fitted, mark it Fuel (clockwise/in leans), Air (clockwise/in richens), or Unknown. " +
            "Enter the current main jet size in Setup so later jetting advice can name a target size."
    WizardStep.DIRECTION_LEARN ->
        "The app does not assume clockwise leans. Record a baseline idle, turn the mixture screw 1/8 turn clockwise, wait 8 seconds, and confirm. " +
            "If RPM and stability barely move, the app asks for one 1/8 turn the other way, then stores whether clockwise leans or richens for this carb profile."
    WizardStep.IDLE_SPEED ->
        "With the engine warm and idling, turn the idle SPEED screw (throttle stop) until RPM sits near the factory idle of about 1800 RPM " +
            "(manual range roughly 1650–1950). Watch the big readout. Do not chase a hunting idle with the speed screw — that is usually mixture or an air leak."
    WizardStep.MIXTURE_SWEEP ->
        "Turn the idle mixture screw in 1/8-turn steps using the learned direction. After each step wait for RPM to settle, then record 5 seconds. " +
            "You are looking for the highest, steadiest idle. Lean tends to hunt; rich tends to lope or four-stroke. " +
            directionStatus(state)
    WizardStep.LEAN_BEST -> {
        val best = bestSampleHint(state) ?: "Record several mixture positions first."
        val richer = when (MixtureDirection.effectiveClockwiseLeans(state.settings.mixtureScrewKind, state.settings.learnedClockwiseLeans)) {
            true -> "counterclockwise"
            false -> "clockwise"
            null -> "the richer direction (learn it first)"
        }
        "$best Then turn $richer (richer) about 1/8 to 1/4 turn from the lean-best peak so the idle is slightly rich of peak RPM. " +
            "That cushion helps the engine take throttle without stumbling."
    }
    WizardStep.RESET_IDLE ->
        "Mixture changes move idle speed. Re-set the idle speed screw to about 1800 RPM (or just below clutch engagement on a kart). Confirm stability is high and the beat is even."
    WizardStep.WOT_CHECK ->
        "Briefly hold wide-open throttle with the engine safely loaded or restrained. A stock governed 212 should settle near 3600 RPM. " +
            "Watch for surge at governed speed — that is often lean main jet, a vacuum leak, or a sticky governor. " +
            "Do not hold WOT unloaded for long. Stock rods and flywheels are not meant for 5000+ RPM. Running ungoverned is risky."
    WizardStep.JETTING ->
        "This carb has no usable mixture screw, or the main jet is fixed. Clean the pilot and main jets, check the intake gasket for leaks, and confirm the float is not sticking. " +
            "If idle still hunts, the pilot jet is likely lean (or there is an air leak). If it lopes, four-strokes, or smokes black, the jetting is rich. " +
            "Use the entered main jet size so the recommendation can name a target, for example go from #36 to #38–#40. Scale follows how badly it hunts or bogs, plus mods and altitude. Log the jet you install so before/after RPM and stability are stored. A $15 adjustable clone carb is often easier than fighting an EPA-capped screw."
    WizardStep.DONE ->
        "Save a log snapshot. Recheck after the engine heat-soaks. If idle is steady near 1800 and governed WOT holds near 3600 without surge, the stock tune is in the window dyno tests use."
}

private fun bestSampleHint(state: TuneUiState): String? {
    if (state.wizardSamples.isEmpty()) return null
    val best = state.wizardSamples.maxWith(compareBy({ it.stabilityScore }, { it.meanRpm }))
    return "Best so far: ${formatTurns(best.turnsFromStart)} at ${best.meanRpm.roundToInt()} RPM, stability ${best.stabilityScore}."
}

private fun formatTurns(turns: Double): String {
    val eighths = (turns * 8).roundToInt()
    return when {
        eighths == 0 -> "start"
        eighths > 0 -> "+$eighths/8"
        else -> "$eighths/8"
    }
}

private fun carbLabel(type: CarbType) = when (type) {
    CarbType.ADJUSTABLE_PILOT -> "Adjustable pilot / mixture screw"
    CarbType.NO_MIXTURE_SCREW -> "No mixture screw / fixed jets"
    CarbType.UNKNOWN -> "Not sure yet"
}

private fun screwKindLabel(kind: MixtureScrewKind) = when (kind) {
    MixtureScrewKind.FUEL -> "Fuel screw (CW leans)"
    MixtureScrewKind.AIR -> "Air screw (CW richens)"
    MixtureScrewKind.UNKNOWN -> "Unknown"
}

private fun directionStatus(state: TuneUiState): String {
    val leans = MixtureDirection.effectiveClockwiseLeans(
        state.settings.mixtureScrewKind,
        state.settings.learnedClockwiseLeans,
    )
    return when (leans) {
        true -> "Stored direction: clockwise leans"
        false -> "Stored direction: clockwise richens"
        null -> "Direction unknown until Fuel/Air is set or the learn step finishes"
    }
}

@Composable
private fun JetChangeFields(state: TuneUiState, onLogJetChange: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text("Installed main jet") },
            modifier = Modifier.weight(1f),
            singleLine = true,
        )
        Button(
            onClick = { onLogJetChange(draft) },
            enabled = draft.isNotBlank() && !state.pendingJetAfter,
            colors = tunerButtonColors(),
        ) {
            Text("Log jet")
        }
    }
    if (state.wizardNote.isNotBlank()) Text(state.wizardNote, color = Muted)
}

@Composable
private fun CarbProfileFields(settings: TuneSettings, onSettings: (TuneSettings) -> Unit) {
    val profile = settings.jetProfile
    var mainDraft by remember(profile.mainJet, profile.scale) {
        mutableStateOf(profile.mainJet?.let { JetAdvisor.formatSize(it, profile.scale) } ?: "")
    }
    var pilotDraft by remember(profile.pilotJet, profile.scale) {
        mutableStateOf(profile.pilotJet?.let { JetAdvisor.formatSize(it, profile.scale) } ?: "")
    }
    var nameDraft by remember(settings.profileName) { mutableStateOf(settings.profileName) }
    Text("Carb / engine profile", fontWeight = FontWeight.Bold)
    OutlinedTextField(
        value = nameDraft,
        onValueChange = {
            nameDraft = it
            onSettings(settings.copy(profileName = it))
        },
        label = { Text("Profile name") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
    Text("Mixture screw", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
    MixtureScrewKind.entries.forEach { kind ->
        FilterChip(
            selected = settings.mixtureScrewKind == kind,
            onClick = { onSettings(settings.copy(mixtureScrewKind = kind, learnedClockwiseLeans = null)) },
            label = { Text(screwKindLabel(kind)) },
        )
    }
    Text(
        when (settings.learnedClockwiseLeans) {
            true -> "Learned: clockwise leans"
            false -> "Learned: clockwise richens"
            null -> "No learned direction stored yet"
        },
        color = Muted,
        fontSize = 13.sp,
    )
    Text("Main jet numbering", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = profile.scale == JetScale.MILLIMETER,
            onClick = { onSettings(settings.copy(jetProfile = profile.copy(scale = JetScale.MILLIMETER))) },
            label = { Text("mm") },
        )
        FilterChip(
            selected = profile.scale == JetScale.CLONE_NUMBER,
            onClick = { onSettings(settings.copy(jetProfile = profile.copy(scale = JetScale.CLONE_NUMBER))) },
            label = { Text("#36 clone") },
        )
        FilterChip(
            selected = profile.scale == JetScale.HUNDREDTH_MM,
            onClick = { onSettings(settings.copy(jetProfile = profile.copy(scale = JetScale.HUNDREDTH_MM))) },
            label = { Text("#72") },
        )
    }
    OutlinedTextField(
        value = mainDraft,
        onValueChange = { mainDraft = it },
        label = { Text("Current main jet") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
    OutlinedButton(
        onClick = {
            val parsed = JetAdvisor.parseSize(mainDraft, profile.scale)
            onSettings(settings.copy(jetProfile = profile.copy(mainJet = parsed)))
        },
    colors = tunerOutlinedButtonColors(),
    ) { Text("Save main jet") }
    OutlinedTextField(
        value = pilotDraft,
        onValueChange = { pilotDraft = it },
        label = { Text("Pilot jet (optional)") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
    OutlinedButton(
        onClick = {
            val parsed = if (pilotDraft.isBlank()) null else JetAdvisor.parseSize(pilotDraft, profile.scale)
            onSettings(settings.copy(jetProfile = profile.copy(pilotJet = parsed)))
        },
    colors = tunerOutlinedButtonColors(),
    ) { Text("Save pilot jet") }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Air filter removed / high-flow", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        Switch(
            checked = profile.airFilterRemoved,
            onCheckedChange = { onSettings(settings.copy(jetProfile = profile.copy(airFilterRemoved = it))) },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Exhaust modified", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        Switch(
            checked = profile.exhaustMod,
            onCheckedChange = { onSettings(settings.copy(jetProfile = profile.copy(exhaustMod = it))) },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Governor removed", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        Switch(
            checked = profile.governorRemoved,
            onCheckedChange = { onSettings(settings.copy(jetProfile = profile.copy(governorRemoved = it))) },
        )
    }
    Text("Altitude  ${profile.altitudeFt} ft", fontWeight = FontWeight.Bold)
    Slider(
        value = profile.altitudeFt.toFloat(),
        onValueChange = { onSettings(settings.copy(jetProfile = profile.copy(altitudeFt = it.roundToInt()))) },
        valueRange = 0f..10000f,
    )
}

private const val SAFETY_TEXT =
    "Wear hearing protection — a stock 212 is rated about 104 dB at 22 feet. Keep hands, clothes, and the phone out of the exhaust, clutch, and rotating shaft. " +
        "The muffler is hot enough to burn. Never exceed a safe RPM on a stock flywheel and rod; governed WOT is about 3600 RPM. " +
        "Removing the governor or throttle stop can let a 212 run past 5000–7000 RPM, which can throw a rod. Work outdoors or with strong ventilation. Fuel is flammable."
