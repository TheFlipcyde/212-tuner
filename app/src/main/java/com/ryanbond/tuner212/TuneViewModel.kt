package com.ryanbond.tuner212

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ryanbond.tuner212.audio.EngineListener
import com.ryanbond.tuner212.audio.ListenConfig
import com.ryanbond.tuner212.audio.ListenPolicy
import com.ryanbond.tuner212.audio.LiveSample
import com.ryanbond.tuner212.data.AppTab
import com.ryanbond.tuner212.data.CarbType
import com.ryanbond.tuner212.data.JetChangeLog
import com.ryanbond.tuner212.data.LearnPhase
import com.ryanbond.tuner212.data.Reading
import com.ryanbond.tuner212.data.Session
import com.ryanbond.tuner212.data.SessionStore
import com.ryanbond.tuner212.data.SettingsStore
import com.ryanbond.tuner212.data.TuneSettings
import com.ryanbond.tuner212.data.TurnLog
import com.ryanbond.tuner212.data.WizardSample
import com.ryanbond.tuner212.data.WizardStep
import com.ryanbond.tuner212.dsp.guide.ClockwiseMixtureEffect
import com.ryanbond.tuner212.dsp.guide.DirectionTrial
import com.ryanbond.tuner212.dsp.guide.IdleObservation
import com.ryanbond.tuner212.dsp.guide.JetAdvisor
import com.ryanbond.tuner212.dsp.guide.MixtureDirection
import com.ryanbond.tuner212.dsp.training.QueueItem
import com.ryanbond.tuner212.dsp.training.TrainingConsent
import com.ryanbond.tuner212.training.TrainingService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

data class TuneUiState(
    val tab: AppTab = AppTab.LIVE,
    val settings: TuneSettings = TuneSettings(),
    val micGranted: Boolean = false,
    val cameraGranted: Boolean = false,
    val mixtureAtLimit: Boolean = false,
    val listening: Boolean = false,
    val rpm: Double? = null,
    val firingHz: Double? = null,
    val confidence: Double = 0.0,
    val signalRms: Double = 0.0,
    val locked: Boolean = false,
    val stabilityScore: Int = 0,
    val stabilityLabel: String = "Idle",
    val stabilityHint: String = "Start listening with the engine running.",
    val hunting: Boolean = false,
    val graph: List<Float> = emptyList(),
    val graphAgeSec: List<Float> = emptyList(),
    val error: String? = null,
    val sessions: List<Session> = emptyList(),
    val selectedSessionId: String? = null,
    val wizardStep: WizardStep = WizardStep.SAFETY,
    val wizardSamples: List<WizardSample> = emptyList(),
    val wizardTurns: Double = 0.0,
    val wizardNote: String = "",
    val recordingSample: Boolean = false,
    val learnPhase: LearnPhase = LearnPhase.IDLE,
    val learnNote: String = "",
    val lastTurnNote: String = "",
    val pendingJetAfter: Boolean = false,
    val showFeedback: Boolean = false,
    val feedbackFromCrash: Boolean = false,
    val pendingCrashPrompt: Boolean = false,
    val trainingConsent: TrainingConsent = TrainingConsent(),
    val pendingTrainingPrompt: Boolean = false,
    val showTrainingConsent: Boolean = false,
    val showTrainingReview: Boolean = false,
    val showTrainingContributions: Boolean = false,
    val trainingItems: List<QueueItem> = emptyList(),
)

class TuneViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val sessionStore = SessionStore(application)
    private val training = (application as TunerApp).training
    private val listener = EngineListener(
        onSample = { sample -> handleSample(sample) },
        onError = { message ->
            _state.update { it.copy(error = message, listening = false) }
        },
    )

    private val _state = MutableStateFlow(
        TuneUiState(
            settings = settingsStore.load(),
            sessions = sessionStore.load(),
            trainingConsent = training.consent(),
            trainingItems = training.items(),
        ),
    )
    val state: StateFlow<TuneUiState> = _state

    private var activeSessionId: String? = null
    private val sampleWindow = ArrayDeque<LiveSample>()
    private var recordUntilMs: Long = 0L
    private val recordBucket = mutableListOf<LiveSample>()
    private val learnBucket = mutableListOf<LiveSample>()
    private var learnJob: Job? = null
    private val learnTrials = mutableListOf<DirectionTrial>()
    private var learnBefore: IdleObservation? = null
    private var pendingTurnIndex: Int? = null
    private var pendingJetIndex: Int? = null
    private var lastTrainingClipMs: Long = 0L

    fun appLog() = (getApplication<Application>() as TunerApp).log

    fun lastCrashTrace(): String? = (getApplication<Application>() as TunerApp).crashStore.read()

    fun offerCrashPromptIfNeeded() {
        val store = (getApplication<Application>() as TunerApp).crashStore
        if (store.shouldPrompt()) {
            store.markPrompted()
            _state.update { it.copy(pendingCrashPrompt = true) }
        }
    }

    fun openFeedback(fromCrash: Boolean = false) {
        _state.update {
            it.copy(
                showFeedback = true,
                feedbackFromCrash = fromCrash,
                pendingCrashPrompt = false,
            )
        }
    }

    fun dismissFeedback() {
        _state.update { it.copy(showFeedback = false, feedbackFromCrash = false) }
    }

    fun dismissCrashPrompt() {
        _state.update { it.copy(pendingCrashPrompt = false) }
    }

    fun offerTrainingPromptIfNeeded() {
        val consent = training.consent()
        if (!consent.closedTestPromptShown && !consent.optedIn) {
            _state.update { it.copy(pendingTrainingPrompt = true) }
        }
    }

    fun dismissTrainingPrompt() {
        training.markClosedTestPromptShown()
        _state.update { it.copy(pendingTrainingPrompt = false, trainingConsent = training.consent()) }
    }

    fun openTrainingConsent() {
        _state.update { it.copy(showTrainingConsent = true, pendingTrainingPrompt = false) }
    }

    fun acceptTraining(consent: TrainingConsent) {
        training.setConsent(consent)
        listener.setCaptureEnabled(consent.optedIn && _state.value.listening && !_state.value.settings.demoMode)
        refreshTraining(showConsent = false)
    }

    fun declineTraining() {
        training.setConsent(training.consent().copy(optedIn = false, closedTestPromptShown = true))
        listener.setCaptureEnabled(false)
        refreshTraining(showConsent = false)
    }

    fun updateTrainingConsent(consent: TrainingConsent) {
        training.setConsent(consent.copy(closedTestPromptShown = true))
        listener.setCaptureEnabled(consent.optedIn && _state.value.listening && !_state.value.settings.demoMode)
        refreshTraining()
    }

    fun openTrainingReview() = _state.update { it.copy(showTrainingReview = true, trainingItems = training.items()) }
    fun closeTrainingReview() = _state.update { it.copy(showTrainingReview = false) }
    fun openTrainingContributions() = _state.update { it.copy(showTrainingContributions = true, trainingItems = training.items()) }
    fun closeTrainingContributions() = _state.update { it.copy(showTrainingContributions = false) }

    fun approveTraining(item: QueueItem, metadataJson: String, payload: ByteArray?) {
        training.approve(item.id, metadataJson, payload)
        refreshTraining()
    }

    fun discardTraining(id: String) {
        training.discard(id)
        refreshTraining()
    }

    fun approveAllPendingTraining() {
        training.items().filter { it.status == "pending_review" }.forEach { item ->
            training.approve(item.id, item.metadataJson, null)
        }
        refreshTraining()
    }

    fun discardAllPendingTraining() {
        training.items().filter { it.status == "pending_review" }.forEach { training.discard(it.id) }
        refreshTraining()
    }

    fun trainingPayload(id: String): ByteArray? = training.payload(id)

    fun deleteTrainingData() {
        training.requestServerDelete()
        refreshTraining()
    }

    fun offerTrainingImage(kind: String, nx: Float, ny: Float, jpeg: ByteArray, width: Int, height: Int) {
        training.offerImage(jpeg, width, height, _state.value.settings, listOf(Triple(kind, nx, ny)))
        refreshTraining()
    }

    fun offerTrainingOutline(jpeg: ByteArray, width: Int, height: Int, marks: List<Triple<String, Float, Float>>) {
        training.offerImage(jpeg, width, height, _state.value.settings, marks)
        refreshTraining()
    }

    fun saveTrainingClip(label: String = "") {
        maybeOfferClip(label, force = true)
    }

    private fun refreshTraining(showConsent: Boolean? = null) {
        _state.update {
            it.copy(
                trainingConsent = training.consent(),
                trainingItems = training.items(),
                showTrainingConsent = showConsent ?: it.showTrainingConsent,
                pendingTrainingPrompt = false,
            )
        }
    }

    private fun maybeOfferClip(label: String, force: Boolean = false) {
        val s = _state.value
        if (!s.trainingConsent.optedIn || !s.listening || s.settings.demoMode) return
        val now = System.currentTimeMillis()
        val pendingReview = s.trainingItems.count { it.status == "pending_review" }
        // Review-before-upload used to queue a clip every 20 s and fill the
        // 24-item cap. Keep a few automatic clips, then wait for review.
        val autoGapMs = if (s.trainingConsent.reviewBeforeUpload) 60_000L else 20_000L
        if (!force && now - lastTrainingClipMs < autoGapMs) return
        if (!force && s.trainingConsent.reviewBeforeUpload && pendingReview >= 3) return
        val pcm = listener.snapshotClip(8.0) ?: return
        lastTrainingClipMs = now
        training.offerAudio(
            pcm = pcm,
            sampleRate = com.ryanbond.tuner212.audio.EngineListener.SAMPLE_RATE,
            settings = s.settings,
            estimatedRpm = s.rpm,
            stabilityScore = s.stabilityScore,
            stabilityLabel = s.stabilityLabel,
            userLabel = label.ifBlank { s.stabilityLabel },
        )
        refreshTraining()
    }

    fun clearCrashAfterReport() {
        (getApplication<Application>() as TunerApp).crashStore.clear()
        _state.update { it.copy(showFeedback = false, feedbackFromCrash = false, pendingCrashPrompt = false) }
    }

    fun onPermissionResult(granted: Boolean) {
        _state.update { it.copy(micGranted = granted) }
    }

    fun onCameraPermissionResult(granted: Boolean) {
        _state.update { it.copy(cameraGranted = granted) }
    }

    fun setMixtureAtLimit(atLimit: Boolean) {
        _state.update { it.copy(mixtureAtLimit = atLimit) }
    }

    fun selectTab(tab: AppTab) {
        _state.update { it.copy(tab = tab) }
        if (ListenPolicy.tabChangeStartsListening(tab) && !_state.value.listening) {
            val s = _state.value
            if (s.micGranted || s.settings.demoMode) startListening()
        }
    }

    fun updateSettings(settings: TuneSettings) {
        settingsStore.save(settings)
        val wasListening = _state.value.listening
        _state.update { it.copy(settings = settings) }
        if (wasListening) {
            stopListening()
            startListening()
        }
    }

    fun toggleListening() {
        if (_state.value.listening) stopListening() else startListening()
    }

    fun startListening() {
        val s = _state.value
        if (!s.micGranted && !s.settings.demoMode) {
            _state.update { it.copy(error = "Microphone permission is required.") }
            return
        }
        ensureSession()
        listener.start(
            ListenConfig(
                engineMode = s.settings.engineMode,
                minRpm = s.settings.minRpm.toDouble(),
                maxRpm = s.settings.maxRpm.toDouble(),
                demoMode = s.settings.demoMode,
                demoRpm = 1800.0,
            ),
        )
        _state.update { it.copy(listening = true, error = null) }
        listener.setCaptureEnabled(training.consent().optedIn && !s.settings.demoMode)
        appLog().add("Listening started demo=${s.settings.demoMode}")
    }

    fun stopListening() {
        listener.stop()
        listener.setCaptureEnabled(false)
        _state.update { it.copy(listening = false) }
    }

    fun saveCurrentReading(note: String = "Manual snapshot") {
        val s = _state.value
        appendReading(
            Reading(
                timestampMs = System.currentTimeMillis(),
                rpm = s.rpm,
                firingHz = s.firingHz,
                stabilityScore = s.stabilityScore,
                stabilityLabel = s.stabilityLabel,
                note = note,
            ),
        )
        maybeOfferClip(note, force = true)
    }

    fun recordWizardSample() {
        if (!_state.value.listening) startListening()
        recordBucket.clear()
        recordUntilMs = System.currentTimeMillis() + 5_000
        _state.update { it.copy(recordingSample = true, wizardNote = "Recording 5 seconds…") }
    }

    fun updateWizard(step: WizardStep? = null, turns: Double? = null) {
        _state.update {
            it.copy(
                wizardStep = step ?: it.wizardStep,
                wizardTurns = turns ?: it.wizardTurns,
            )
        }
    }

    fun selectSession(id: String?) {
        _state.update { it.copy(selectedSessionId = id) }
    }

    fun clearLog() {
        sessionStore.save(emptyList())
        activeSessionId = null
        _state.update { it.copy(sessions = emptyList(), selectedSessionId = null) }
    }

    fun startDirectionLearn() {
        if (!_state.value.listening) startListening()
        learnTrials.clear()
        learnBefore = null
        _state.update {
            it.copy(
                learnPhase = LearnPhase.BASELINE,
                learnNote = "Hold a steady idle. Recording baseline for 8 seconds…",
            )
        }
        captureLearnWindow(LearnPhase.BASELINE) { obs ->
            learnBefore = obs
            _state.update {
                it.copy(
                    learnPhase = LearnPhase.WAIT_CLOCKWISE,
                    learnNote = "Baseline ${obs.meanRpm.roundToInt()} RPM, stability ${obs.stabilityScore}. " +
                        "Turn the mixture screw 1/8 turn clockwise, then confirm.",
                )
            }
        }
    }

    fun confirmLearnTurn(clockwiseEighths: Int) {
        confirmLearnTurn(clockwiseEighths, "user")
    }

    private fun confirmLearnTurn(clockwiseEighths: Int, source: String) {
        val phase = _state.value.learnPhase
        if (phase != LearnPhase.WAIT_CLOCKWISE && phase != LearnPhase.WAIT_COUNTERCLOCKWISE) return
        logTurn(clockwiseEighths.toDouble(), source, if (source == "camera") 0.7f else 1f)
        maybeOfferClip("screw turned ${clockwiseEighths}/8 ${if (clockwiseEighths >= 0) "CW" else "CCW"}", force = true)
        val settlePhase = if (phase == LearnPhase.WAIT_CLOCKWISE) {
            LearnPhase.SETTLE_CLOCKWISE
        } else {
            LearnPhase.SETTLE_COUNTERCLOCKWISE
        }
        _state.update {
            it.copy(
                learnPhase = settlePhase,
                learnNote = "Settling 8 seconds after the ${if (clockwiseEighths > 0) "clockwise" else "counterclockwise"} turn…",
            )
        }
        captureLearnWindow(settlePhase) { after ->
            val before = learnBefore ?: after
            learnTrials += DirectionTrial(clockwiseEighths, before, after)
            val inference = MixtureDirection.infer(learnTrials)
            if (inference.confident) {
                val leans = inference.effect == ClockwiseMixtureEffect.LEANS
                val settings = _state.value.settings.copy(learnedClockwiseLeans = leans)
                settingsStore.save(settings)
                _state.update {
                    it.copy(
                        settings = settings,
                        learnPhase = LearnPhase.DONE,
                        learnNote = inference.reason + if (leans) {
                            " Stored: clockwise leans."
                        } else {
                            " Stored: clockwise richens."
                        },
                    )
                }
            } else if (inference.needsOppositeTrial && learnTrials.size < 2) {
                learnBefore = after
                _state.update {
                    it.copy(
                        learnPhase = LearnPhase.WAIT_COUNTERCLOCKWISE,
                        learnNote = inference.reason + " Turn 1/8 counterclockwise, then confirm.",
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        learnPhase = LearnPhase.DONE,
                        learnNote = inference.reason,
                    )
                }
            }
        }
    }

    fun onCameraMeasuredTurn(clockwiseEighths: Double, confidence: Float) {
        if (abs(clockwiseEighths) < 0.45) return
        logTurn(clockwiseEighths, "camera", confidence)
        val phase = _state.value.learnPhase
        if (phase == LearnPhase.WAIT_CLOCKWISE && clockwiseEighths > 0.5) {
            confirmLearnTurn(1, "camera")
        } else if (phase == LearnPhase.WAIT_COUNTERCLOCKWISE && clockwiseEighths < -0.5) {
            confirmLearnTurn(-1, "camera")
        }
    }

    fun confirmUserTurn(clockwiseEighths: Int) {
        logTurn(clockwiseEighths.toDouble(), "user", 1f)
        maybeOfferClip("screw turned ${clockwiseEighths}/8", force = true)
        val phase = _state.value.learnPhase
        if (phase == LearnPhase.WAIT_CLOCKWISE || phase == LearnPhase.WAIT_COUNTERCLOCKWISE) {
            confirmLearnTurn(clockwiseEighths, "user")
        }
    }

    fun logJetChange(toRaw: String) {
        val settings = _state.value.settings
        val scale = settings.jetProfile.scale
        val toValue = JetAdvisor.parseSize(toRaw, scale) ?: return
        val fromLabel = settings.jetProfile.mainJet?.let { JetAdvisor.formatSize(it, scale) } ?: "unknown"
        val toLabel = JetAdvisor.formatSize(toValue, scale)
        val s = _state.value
        val change = JetChangeLog(
            timestampMs = System.currentTimeMillis(),
            fromLabel = fromLabel,
            toLabel = toLabel,
            rpmBefore = s.rpm,
            stabilityBefore = s.stabilityScore,
            note = "Main jet $fromLabel → $toLabel",
        )
        ensureSession()
        val id = activeSessionId ?: return
        val sessions = s.sessions.map { session ->
            if (session.id == id) session.copy(jetChanges = session.jetChanges + change) else session
        }
        sessionStore.save(sessions)
        val updated = settings.copy(jetProfile = settings.jetProfile.copy(mainJet = toValue))
        settingsStore.save(updated)
        pendingJetIndex = (sessions.firstOrNull { it.id == id }?.jetChanges?.lastIndex)
        _state.update {
            it.copy(
                settings = updated,
                sessions = sessions,
                pendingJetAfter = true,
                wizardNote = "Logged jet $fromLabel → $toLabel. Settling 8 seconds for the after reading…",
            )
        }
        appendReading(
            Reading(
                timestampMs = change.timestampMs,
                rpm = s.rpm,
                firingHz = s.firingHz,
                stabilityScore = s.stabilityScore,
                stabilityLabel = s.stabilityLabel,
                note = "Jet change $fromLabel → $toLabel before",
            ),
        )
        maybeOfferClip("jet $toLabel", force = true)
        viewModelScope.launch {
            delay(8_000)
            val after = _state.value
            val jetIndex = pendingJetIndex ?: return@launch
            val updatedSessions = after.sessions.map { session ->
                if (session.id != id) session else session.copy(
                    jetChanges = session.jetChanges.mapIndexed { index, item ->
                        if (index == jetIndex) {
                            item.copy(rpmAfter = after.rpm, stabilityAfter = after.stabilityScore)
                        } else {
                            item
                        }
                    },
                )
            }
            sessionStore.save(updatedSessions)
            pendingJetIndex = null
            _state.update {
                it.copy(
                    sessions = updatedSessions,
                    pendingJetAfter = false,
                    wizardNote = "Jet $toLabel after: ${after.rpm?.roundToInt() ?: "----"} RPM, stability ${after.stabilityScore}.",
                )
            }
            appendReading(
                Reading(
                    timestampMs = System.currentTimeMillis(),
                    rpm = after.rpm,
                    firingHz = after.firingHz,
                    stabilityScore = after.stabilityScore,
                    stabilityLabel = after.stabilityLabel,
                    note = "Jet change $toLabel after",
                ),
            )
        }
    }

    override fun onCleared() {
        listener.stop()
        learnJob?.cancel()
        super.onCleared()
    }

    private fun captureLearnWindow(phase: LearnPhase, onDone: (IdleObservation) -> Unit) {
        learnJob?.cancel()
        learnBucket.clear()
        learnJob = viewModelScope.launch {
            val end = System.currentTimeMillis() + 8_000
            while (System.currentTimeMillis() < end) {
                delay(200)
            }
            val obs = observationFrom(learnBucket)
            if (_state.value.learnPhase == phase) onDone(obs)
        }
    }

    private fun observationFrom(samples: List<LiveSample>): IdleObservation {
        val rpms = samples.mapNotNull { it.smoothedRpm }
        val mean = if (rpms.isEmpty()) _state.value.rpm ?: 0.0 else rpms.average()
        val score = if (samples.isEmpty()) _state.value.stabilityScore else samples.map { it.stability.score }.average().toInt()
        val hunting = samples.lastOrNull()?.stability?.hunting ?: _state.value.hunting
        val label = samples.lastOrNull()?.stability?.label ?: _state.value.stabilityLabel
        return IdleObservation(mean, score, hunting, label)
    }

    private fun logTurn(clockwiseEighths: Double, source: String, confidence: Float) {
        val s = _state.value
        val turn = TurnLog(
            timestampMs = System.currentTimeMillis(),
            clockwiseEighths = clockwiseEighths,
            source = source,
            confidence = confidence,
            rpmBefore = s.rpm,
            stabilityBefore = s.stabilityScore,
        )
        ensureSession()
        val id = activeSessionId ?: return
        val sessions = s.sessions.map { session ->
            if (session.id == id) session.copy(turns = session.turns + turn) else session
        }
        sessionStore.save(sessions)
        pendingTurnIndex = sessions.first { it.id == id }.turns.lastIndex
        val dir = if (clockwiseEighths >= 0) "CW" else "CCW"
        val eighths = abs(clockwiseEighths)
        _state.update {
            it.copy(
                sessions = sessions,
                lastTurnNote = "Logged ${"%.2f".format(eighths)} eighths $dir from $source. Waiting for RPM/stability…",
            )
        }
        viewModelScope.launch {
            delay(8_000)
            val after = _state.value
            val index = pendingTurnIndex ?: return@launch
            val updated = after.sessions.map { session ->
                if (session.id != id) session else session.copy(
                    turns = session.turns.mapIndexed { i, item ->
                        if (i == index) item.copy(rpmAfter = after.rpm, stabilityAfter = after.stabilityScore) else item
                    },
                )
            }
            sessionStore.save(updated)
            pendingTurnIndex = null
            _state.update {
                it.copy(
                    sessions = updated,
                    lastTurnNote = "Turn ${"%.2f".format(eighths)} eighths $dir: " +
                        "${s.rpm?.roundToInt() ?: "----"}→${after.rpm?.roundToInt() ?: "----"} RPM, " +
                        "stability ${s.stabilityScore}→${after.stabilityScore}.",
                )
            }
        }
    }

    private fun handleSample(sample: LiveSample) {
        sampleWindow.addLast(sample)
        while (sampleWindow.size > 150) sampleWindow.removeFirst()

        if (_state.value.recordingSample) {
            recordBucket += sample
            if (System.currentTimeMillis() >= recordUntilMs) {
                finishWizardSample()
            }
        }
        maybeOfferClip(_state.value.stabilityLabel)
        if (_state.value.learnPhase == LearnPhase.BASELINE ||
            _state.value.learnPhase == LearnPhase.SETTLE_CLOCKWISE ||
            _state.value.learnPhase == LearnPhase.SETTLE_COUNTERCLOCKWISE
        ) {
            learnBucket += sample
        }

        val plotted = sampleWindow.filter { it.smoothedRpm != null }
        val newestMs = plotted.lastOrNull()?.timestampMs
        val graph = plotted.map { it.smoothedRpm!!.toFloat() }
        val graphAgeSec = if (newestMs == null) {
            emptyList()
        } else {
            plotted.map { ((newestMs - it.timestampMs).coerceAtLeast(0L)) / 1000f }
        }
        _state.update {
            it.copy(
                rpm = sample.smoothedRpm,
                firingHz = sample.estimate.firingHz,
                confidence = sample.estimate.confidence,
                signalRms = sample.estimate.signalRms,
                locked = sample.estimate.locked,
                stabilityScore = sample.stability.score,
                stabilityLabel = sample.stability.label,
                stabilityHint = sample.stability.hint,
                hunting = sample.stability.hunting,
                graph = graph,
                graphAgeSec = graphAgeSec,
            )
        }
    }

    private fun finishWizardSample() {
        val rpms = recordBucket.mapNotNull { it.smoothedRpm }
        val mean = if (rpms.isEmpty()) 0.0 else rpms.average()
        val score = recordBucket.map { it.stability.score }.average().toInt()
        val label = recordBucket.lastOrNull()?.stability?.label ?: "—"
        val turns = _state.value.wizardTurns
        maybeOfferClip("wizard sample: $label", force = true)
        val sample = WizardSample(turns, mean, score, label)
        recordBucket.clear()
        _state.update {
            it.copy(
                recordingSample = false,
                wizardSamples = it.wizardSamples + sample,
                wizardNote = "Recorded ${"%.0f".format(mean)} RPM at ${formatTurns(turns)}.",
            )
        }
        appendReading(
            Reading(
                timestampMs = System.currentTimeMillis(),
                rpm = mean,
                firingHz = null,
                stabilityScore = score,
                stabilityLabel = label,
                note = "Wizard ${formatTurns(turns)}",
            ),
        )
    }

    private fun formatTurns(turns: Double): String {
        val eighths = (turns * 8).toInt()
        return if (eighths == 0) "start" else "${eighths}/8 turn"
    }

    private fun ensureSession() {
        if (activeSessionId != null) return
        val session = Session(
            id = UUID.randomUUID().toString(),
            startedAtMs = System.currentTimeMillis(),
            title = "Listen ${java.text.SimpleDateFormat("MMM d HH:mm", java.util.Locale.US).format(java.util.Date())}",
            readings = emptyList(),
        )
        activeSessionId = session.id
        val sessions = listOf(session) + _state.value.sessions
        sessionStore.save(sessions)
        _state.update { it.copy(sessions = sessions, selectedSessionId = session.id) }
    }

    private fun appendReading(reading: Reading) {
        ensureSession()
        val id = activeSessionId ?: return
        val sessions = _state.value.sessions.map { session ->
            if (session.id == id) session.copy(readings = session.readings + reading) else session
        }
        sessionStore.save(sessions)
        _state.update { it.copy(sessions = sessions) }
    }
}
