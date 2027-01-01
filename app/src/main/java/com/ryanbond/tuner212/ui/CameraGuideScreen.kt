package com.ryanbond.tuner212.ui

import android.content.res.Configuration
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ryanbond.tuner212.TuneUiState
import com.ryanbond.tuner212.camera.CarbGuideSession
import com.ryanbond.tuner212.camera.FrameConverter
import com.ryanbond.tuner212.camera.GuideOverlayCue
import com.ryanbond.tuner212.camera.GuideOverlayPoint
import com.ryanbond.tuner212.camera.TfliteCarbDetector
import com.ryanbond.tuner212.camera.guideOverlayCue
import com.ryanbond.tuner212.camera.guideScrewLabel
import com.ryanbond.tuner212.camera.markIsDimmed
import com.ryanbond.tuner212.data.CarbType
import com.ryanbond.tuner212.data.WizardStep
import com.ryanbond.tuner212.dsp.guide.CarbGuideAdvisor
import com.ryanbond.tuner212.dsp.guide.CarbLandmark
import com.ryanbond.tuner212.dsp.guide.GuideAdvice
import com.ryanbond.tuner212.dsp.guide.GuideCarbKind
import com.ryanbond.tuner212.dsp.guide.GuideInputs
import com.ryanbond.tuner212.dsp.guide.GuidePhase
import com.ryanbond.tuner212.dsp.guide.GuideSample
import com.ryanbond.tuner212.dsp.guide.MixtureDirection
import com.ryanbond.tuner212.dsp.guide.MixtureScrewKind
import com.ryanbond.tuner212.dsp.guide.TurnDirection
import com.ryanbond.tuner212.ui.theme.CameraOverlayTheme
import com.ryanbond.tuner212.ui.theme.OverlayAmber
import com.ryanbond.tuner212.ui.theme.OverlayDanger
import com.ryanbond.tuner212.ui.theme.OverlayMint
import com.ryanbond.tuner212.ui.theme.OverlayMuted
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import com.ryanbond.tuner212.ui.theme.tunerButtonColors
import com.ryanbond.tuner212.ui.theme.tunerOutlinedButtonColors

@Composable
fun CameraGuideScreen(
    state: TuneUiState,
    onStartStop: () -> Unit,
    onRequestCameraPermission: () -> Unit,
    onMixtureAtLimit: (Boolean) -> Unit,
    onStartDirectionLearn: () -> Unit,
    onConfirmLearnTurn: (Int) -> Unit,
    onConfirmUserTurn: (Int) -> Unit,
    onCameraMeasuredTurn: (Double, Float) -> Unit,
    onLogJetChange: (String) -> Unit,
    onTrainingMark: (String, Float, Float, ByteArray, Int, Int) -> Unit = { _, _, _, _, _, _ -> },
    onTrainingOutline: (ByteArray, Int, Int, List<Triple<String, Float, Float>>) -> Unit = { _, _, _, _ -> },
) {
    val context = LocalContext.current
    val detector = remember { TfliteCarbDetector(context) }
    val session = remember { CarbGuideSession(detector) }
    DisposableEffect(Unit) {
        onDispose {
            session.clear()
            detector.close()
        }
    }

    var overlay by remember { mutableStateOf<List<GuideOverlayPoint>>(emptyList()) }
    var markTarget by remember { mutableStateOf(CarbLandmark.IDLE_SPEED) }
    var outlineMode by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var frameSize by remember { mutableStateOf(320 to 240) }
    var latestJpeg by remember { mutableStateOf<ByteArray?>(null) }
    var jpegSize by remember { mutableStateOf(1 to 1) }
    var sheetOpen by remember { mutableStateOf(false) }
    val outline = remember {
        mutableStateMapOf(
            CarbLandmark.IDLE_SPEED to (0.34f to 0.42f),
            CarbLandmark.MIXTURE to (0.62f to 0.48f),
            CarbLandmark.BOWL to (0.50f to 0.78f),
        )
    }

    val advice = remember(state) { CarbGuideAdvisor.advise(state.toGuideInputs()) }
    val cue = remember(advice, state.settings.mixtureScrewKind) {
        guideOverlayCue(advice, state.settings.mixtureScrewKind)
    }
    val pulse = 1f
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val showMixture = state.settings.carbType != CarbType.NO_MIXTURE_SCREW
    val idleMark = CarbLandmark.IDLE_SPEED

    fun visibleOverlay(): List<GuideOverlayPoint> {
        fun keep(kind: CarbLandmark): Boolean {
            if (!showMixture && kind == CarbLandmark.MIXTURE) return false
            return true
        }
        val points = if (outlineMode) {
            outline
                .filterKeys { keep(it) }
                .map { (kind, pos) -> GuideOverlayPoint(kind, pos.first, pos.second, locked = true, score = 1f) }
        } else {
            overlay.filter { keep(it.kind) }
        }
        return points
    }

    val cameraLayer: @Composable BoxScope.() -> Unit = {
        if (state.cameraGranted) {
            CameraPreview(
                captureJpeg = state.trainingConsent.optedIn,
                onFrame = { gray ->
                    frameSize = gray.width to gray.height
                    val result = session.onFrame(gray)
                    overlay = result.overlay
                    result.measuredTurn?.let { turn ->
                        onCameraMeasuredTurn(turn.clockwiseEighths, turn.confidence)
                    }
                },
                onJpeg = { jpeg, width, height ->
                    latestJpeg = jpeg
                    jpegSize = width to height
                },
                onError = { cameraError = it },
            )
        } else {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Camera permission is required for the carb guide.", color = OverlayDanger)
                    Button(onClick = onRequestCameraPermission, colors = tunerButtonColors()) { Text("Grant camera") }
                }
            }
        }
        GuideOverlay(
            overlay = visibleOverlay(),
            outlineMode = outlineMode,
            outline = outline,
            cue = cue,
            pulse = pulse,
            frameWidth = frameSize.first,
            frameHeight = frameSize.second,
            showMixture = showMixture,
            mixtureKind = state.settings.mixtureScrewKind,
            onTap = { nx, ny ->
                if (!outlineMode) {
                    session.mark(markTarget, nx, ny)
                    overlay = session.current(frameSize.first, frameSize.second)
                    latestJpeg?.let { jpeg ->
                        onTrainingMark(markTarget.name.lowercase(), nx, ny, jpeg, jpegSize.first, jpegSize.second)
                    }
                }
            },
            onOutlineDrag = { kind, nx, ny ->
                outline[kind] = nx to ny
            },
        )
        cameraError?.let {
            Text(
                it,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 72.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }

    val controls: @Composable (Modifier) -> Unit = { modifier ->
        GuideControls(
            modifier = modifier,
            state = state,
            advice = advice,
            cue = cue,
            overlay = overlay,
            markTarget = markTarget,
            outlineMode = outlineMode,
            sheetOpen = sheetOpen || landscape,
            landscape = landscape,
            detectorReady = session.detectorReady,
            detectorName = session.detectorName,
            showMixture = showMixture,
            onStartStop = onStartStop,
            onToggleSheet = { sheetOpen = !sheetOpen },
            onMarkTarget = {
                outlineMode = false
                markTarget = it
            },
            onToggleOutline = { outlineMode = !outlineMode },
            onLockOutline = {
                val points = outline
                    .filterKeys {
                        showMixture || it != CarbLandmark.MIXTURE
                    }
                    .mapValues { it.value }
                session.lockOutline(points)
                overlay = session.current(frameSize.first, frameSize.second)
                latestJpeg?.let { jpeg ->
                    onTrainingOutline(
                        jpeg,
                        jpegSize.first,
                        jpegSize.second,
                        points.map { Triple(it.key.name.lowercase(), it.value.first, it.value.second) },
                    )
                }
                outlineMode = false
            },
            onClear = {
                session.clear()
                overlay = emptyList()
            },
            onMixtureAtLimit = onMixtureAtLimit,
            onStartDirectionLearn = onStartDirectionLearn,
            onConfirmLearnTurn = onConfirmLearnTurn,
            onConfirmUserTurn = onConfirmUserTurn,
            onLogJetChange = onLogJetChange,
        )
    }

    CameraOverlayTheme {
    if (landscape) {
        Row(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                cameraLayer()
                GuideTopChips(
                    state = state,
                    markTarget = markTarget,
                    outlineMode = outlineMode,
                    showMixture = showMixture,
                    mixtureKind = state.settings.mixtureScrewKind,
                    idleMark = idleMark,
                    onStartStop = onStartStop,
                    onMarkTarget = {
                        outlineMode = false
                        markTarget = it
                    },
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
            controls(
                Modifier
                    .widthIn(min = 220.dp, max = 280.dp)
                    .fillMaxHeight()
                    .background(Color(0xF2151C24)),
            )
        }
    } else {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            cameraLayer()
            GuideTopChips(
                state = state,
                markTarget = markTarget,
                outlineMode = outlineMode,
                showMixture = showMixture,
                mixtureKind = state.settings.mixtureScrewKind,
                idleMark = idleMark,
                onStartStop = onStartStop,
                onMarkTarget = {
                    outlineMode = false
                    markTarget = it
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
            controls(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }
    }
    }
}

@Composable
private fun GuideTopChips(
    state: TuneUiState,
    markTarget: CarbLandmark,
    outlineMode: Boolean,
    showMixture: Boolean,
    mixtureKind: MixtureScrewKind,
    idleMark: CarbLandmark,
    onStartStop: () -> Unit,
    onMarkTarget: (CarbLandmark) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .background(Color(0xCC000000), RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "${state.rpm?.roundToInt() ?: "----"} RPM",
                    color = if (state.locked) OverlayAmber else Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    "${state.stabilityScore} ${state.stabilityLabel}",
                    color = if (state.stabilityScore >= 70) OverlayMint else OverlayAmber,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                if (state.listening) "STOP" else "LISTEN",
                color = Color.Black,
                fontWeight = FontWeight.Black,
                fontSize = 13.sp,
                modifier = Modifier
                    .background(if (state.listening) OverlayDanger else OverlayAmber, RoundedCornerShape(20.dp))
                    .clickable(onClick = onStartStop)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OverlayChip(
                selected = markTarget == idleMark && !outlineMode,
                label = guideScrewLabel(idleMark, mixtureKind),
                onClick = { onMarkTarget(idleMark) },
            )
            if (showMixture) {
                OverlayChip(
                    selected = markTarget == CarbLandmark.MIXTURE && !outlineMode,
                    label = guideScrewLabel(CarbLandmark.MIXTURE, mixtureKind),
                    onClick = { onMarkTarget(CarbLandmark.MIXTURE) },
                )
            }
            OverlayChip(
                selected = markTarget == CarbLandmark.BOWL && !outlineMode,
                label = "Bowl",
                onClick = { onMarkTarget(CarbLandmark.BOWL) },
            )
        }
    }
}

@Composable
private fun OverlayChip(selected: Boolean, label: String, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.Black else Color.White,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier
            .background(if (selected) OverlayAmber else Color(0xCC000000), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun GuideControls(
    modifier: Modifier,
    state: TuneUiState,
    advice: GuideAdvice,
    cue: GuideOverlayCue,
    overlay: List<GuideOverlayPoint>,
    markTarget: CarbLandmark,
    outlineMode: Boolean,
    sheetOpen: Boolean,
    landscape: Boolean,
    detectorReady: Boolean,
    detectorName: String,
    showMixture: Boolean,
    onStartStop: () -> Unit,
    onToggleSheet: () -> Unit,
    onMarkTarget: (CarbLandmark) -> Unit,
    onToggleOutline: () -> Unit,
    onLockOutline: () -> Unit,
    onClear: () -> Unit,
    onMixtureAtLimit: (Boolean) -> Unit,
    onStartDirectionLearn: () -> Unit,
    onConfirmLearnTurn: (Int) -> Unit,
    onConfirmUserTurn: (Int) -> Unit,
    onLogJetChange: (String) -> Unit,
) {
    val lost = overlay.filter { !it.locked }
    Column(
        modifier = modifier
            .background(Color(0xE6151C24), if (landscape) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !landscape, onClick = onToggleSheet),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    cueHeadline(cue, advice),
                    color = OverlayAmber,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
                if (lost.isNotEmpty()) {
                    Text(
                        "Lost ${lost.joinToString { guideScrewLabel(it.kind, state.settings.mixtureScrewKind) }} — tap again.",
                        color = OverlayDanger,
                        fontSize = 12.sp,
                    )
                }
            }
            if (!landscape) {
                Text(if (sheetOpen) "Hide" else "More", color = OverlayMint, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
        if (sheetOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (landscape) Modifier.weight(1f) else Modifier.heightIn(max = 280.dp))
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(advice.summary, color = Color.White, fontSize = 13.sp)
                WhyTap(
                    advice.directionNote + " " + if (detectorReady) {
                        "Detector: $detectorName. Tap a screw chip, then tap that screw on the image."
                    } else {
                        "Tap a screw chip, then tap that screw. Hold steady so the mark can follow."
                    },
                    color = OverlayMuted,
                    actionColor = OverlayAmber,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onToggleOutline, colors = tunerOutlinedButtonColors()) {
                        Text(if (outlineMode) "Outline on" else "Align outline")
                    }
                    if (outlineMode) {
                        Button(onClick = onLockOutline, colors = tunerButtonColors()) { Text("Lock outline") }
                    }
                    OutlinedButton(onClick = onClear, colors = tunerOutlinedButtonColors()) { Text("Clear marks") }
                }
                if (showMixture) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Mixture screw at limit", modifier = Modifier.weight(1f), color = OverlayMuted)
                        Switch(checked = state.mixtureAtLimit, onCheckedChange = onMixtureAtLimit)
                    }
                    Text(directionStatus(state), color = OverlayMint, fontSize = 13.sp)
                    if (state.learnPhase == com.ryanbond.tuner212.data.LearnPhase.IDLE ||
                        state.learnPhase == com.ryanbond.tuner212.data.LearnPhase.DONE
                    ) {
                        OutlinedButton(onClick = onStartDirectionLearn, colors = tunerOutlinedButtonColors()) { Text("Learn mixture direction") }
                    }
                    if (state.learnNote.isNotBlank()) Text(state.learnNote, color = OverlayAmber, fontSize = 13.sp)
                    if (state.learnPhase == com.ryanbond.tuner212.data.LearnPhase.WAIT_CLOCKWISE) {
                        Button(onClick = { onConfirmLearnTurn(1) }, colors = tunerButtonColors()) { Text("I turned it 1/8 CW") }
                    }
                    if (state.learnPhase == com.ryanbond.tuner212.data.LearnPhase.WAIT_COUNTERCLOCKWISE) {
                        Button(onClick = { onConfirmLearnTurn(-1) }, colors = tunerButtonColors()) { Text("I turned it 1/8 CCW") }
                    }
                    Text("If the camera cannot read the slot, confirm the turn:", color = OverlayMuted, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(onClick = { onConfirmUserTurn(1) }, colors = tunerOutlinedButtonColors()) { Text("1/8 CW") }
                        OutlinedButton(onClick = { onConfirmUserTurn(-1) }, colors = tunerOutlinedButtonColors()) { Text("1/8 CCW") }
                        OutlinedButton(onClick = { onConfirmUserTurn(2) }, colors = tunerOutlinedButtonColors()) { Text("1/4 CW") }
                        OutlinedButton(onClick = { onConfirmUserTurn(-2) }, colors = tunerOutlinedButtonColors()) { Text("1/4 CCW") }
                    }
                    if (state.lastTurnNote.isNotBlank()) Text(state.lastTurnNote, color = OverlayMuted, fontSize = 12.sp)
                }
                if (advice.bowl.show) {
                    BowlCallout(advice)
                    JetChangeRow(state, onLogJetChange)
                }
                if (landscape) {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onStartStop,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.listening) OverlayDanger else OverlayAmber,
                            contentColor = Color.Black,
                            disabledContainerColor = Color(0xFF24303A),
                            disabledContentColor = OverlayMuted,
                        ),
                    ) {
                        Text(if (state.listening) "STOP" else "LISTEN")
                    }
                }
                // markTarget is chosen from the top chips; keep the selected name visible in the sheet.
                Text(
                    "Marking: ${guideScrewLabel(markTarget, state.settings.mixtureScrewKind)}",
                    color = OverlayMuted,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

private fun cueHeadline(cue: GuideOverlayCue, advice: GuideAdvice): String {
    if (cue.bowlChange) return advice.bowl.headline.ifBlank { "Change the jet at the bowl" }
    if (cue.needsTurn) {
        val way = if (cue.direction == TurnDirection.CLOCKWISE) "clockwise" else "counterclockwise"
        return "Turn ${cue.screwLabel} $way ${cue.amountLabel}"
    }
    return advice.summary
}

@Composable
private fun CameraPreview(
    captureJpeg: Boolean,
    onFrame: (com.ryanbond.tuner212.dsp.guide.GrayImage) -> Unit,
    onJpeg: (ByteArray, Int, Int) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val frameCallback = rememberUpdatedState(onFrame)
    val jpegCallback = rememberUpdatedState(onJpeg)
    val captureJpegState = rememberUpdatedState(captureJpeg)
    val errorCallback = rememberUpdatedState(onError)
    var lastJpegAt = remember { longArrayOf(0L) }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val listener = Runnable {
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { image ->
                    try {
                        val gray = FrameConverter.toUprightGray(image)
                        previewView.post { frameCallback.value(gray) }
                        val now = System.currentTimeMillis()
                        if (captureJpegState.value && now - lastJpegAt[0] > 1500) {
                            val jpeg = FrameConverter.toUprightJpeg(image)
                            if (jpeg != null) {
                                lastJpegAt[0] = now
                                val decoded = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
                                val w = decoded?.width ?: gray.width
                                val h = decoded?.height ?: gray.height
                                decoded?.recycle()
                                previewView.post { jpegCallback.value(jpeg, w, h) }
                            }
                        }
                    } catch (t: Throwable) {
                        previewView.post { errorCallback.value(t.message ?: "Camera frame failed") }
                    } finally {
                        image.close()
                    }
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis,
                )
            } catch (t: Throwable) {
                errorCallback.value(t.message ?: "Could not open the camera")
            }
        }
        cameraProviderFuture.addListener(listener, mainExecutor)
        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
            }
            analysisExecutor.shutdown()
        }
    }

    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}

@Composable
private fun GuideOverlay(
    overlay: List<GuideOverlayPoint>,
    outlineMode: Boolean,
    outline: Map<CarbLandmark, Pair<Float, Float>>,
    cue: GuideOverlayCue,
    pulse: Float,
    frameWidth: Int,
    frameHeight: Int,
    showMixture: Boolean,
    mixtureKind: MixtureScrewKind,
    onTap: (Float, Float) -> Unit,
    onOutlineDrag: (CarbLandmark, Float, Float) -> Unit,
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(outlineMode, frameWidth, frameHeight) {
                if (!outlineMode) {
                    detectTapGestures { offset ->
                        val mapped = viewToNormalized(
                            offset.x,
                            offset.y,
                            size.width.toFloat(),
                            size.height.toFloat(),
                            frameWidth.toFloat(),
                            frameHeight.toFloat(),
                        )
                        onTap(mapped.first, mapped.second)
                    }
                }
            }
            .pointerInput(outlineMode, frameWidth, frameHeight, showMixture) {
                if (outlineMode) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val mapped = viewToNormalized(
                            change.position.x,
                            change.position.y,
                            size.width.toFloat(),
                            size.height.toFloat(),
                            frameWidth.toFloat(),
                            frameHeight.toFloat(),
                        )
                        val nearest = outline.keys
                            .filter { kind ->
                                (showMixture || kind != CarbLandmark.MIXTURE)
                            }
                            .minByOrNull { kind ->
                                val p = outline[kind] ?: return@minByOrNull Float.MAX_VALUE
                                val dx = p.first - mapped.first
                                val dy = p.second - mapped.second
                                dx * dx + dy * dy
                            }
                        if (nearest != null) onOutlineDrag(nearest, mapped.first, mapped.second)
                    }
                }
            },
    ) {
        fun toView(nx: Float, ny: Float): Offset {
            val scale = max(size.width / frameWidth.coerceAtLeast(1), size.height / frameHeight.coerceAtLeast(1))
            val dx = (size.width - frameWidth * scale) / 2f
            val dy = (size.height - frameHeight * scale) / 2f
            return Offset(dx + nx * (frameWidth - 1) * scale, dy + ny * (frameHeight - 1) * scale)
        }

        val ring = 34.dp.toPx()
        val arrowRadius = ring + 20.dp.toPx()
        overlay.forEach { point ->
            val center = toView(point.x, point.y)
            val dimmed = markIsDimmed(point.kind, cue) && !outlineMode
            val active = !outlineMode && cue.target == point.kind && point.locked
            val label = guideScrewLabel(point.kind, mixtureKind)
            if (!point.locked) {
                drawHighlightRing(center, ring, OverlayDanger.copy(alpha = if (dimmed) 0.55f else 1f), dimmed)
                drawOutlinedLabel(label, center, ring, Color.White.copy(alpha = 0.85f), dimmed = true, preferBelow = center.y < 260.dp.toPx())
                return@forEach
            }
            if (dimmed) {
                val dimRing = ring * 0.82f
                drawCircle(
                    color = Color.Black.copy(alpha = 0.8f),
                    radius = dimRing,
                    center = center,
                    style = Stroke(width = 8.dp.toPx()),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.72f),
                    radius = dimRing,
                    center = center,
                    style = Stroke(width = 3.dp.toPx()),
                )
                drawOutlinedLabel(label, center, dimRing, Color.White.copy(alpha = 0.78f), dimmed = true, preferBelow = center.y < 260.dp.toPx())
                return@forEach
            }
            val ringColor = if (active) OverlayAmber else OverlayMint
            drawHighlightRing(center, ring, ringColor, dimmed = false)
            if (active && cue.needsTurn) {
                drawTurnArrow(
                    center = center,
                    radius = arrowRadius,
                    clockwise = cue.direction == TurnDirection.CLOCKWISE,
                    color = OverlayAmber,
                )
                drawAmountBadge(cue.amountLabel, center, arrowRadius, size.width)
            } else if (active && cue.bowlChange) {
                drawAmountBadge("JET", center, arrowRadius, size.width)
            }
            drawOutlinedLabel(
                label,
                center,
                if (active && cue.needsTurn) arrowRadius else ring,
                Color.White,
                dimmed = false,
                preferBelow = center.y < 260.dp.toPx(),
            )
        }
    }
}

private fun DrawScope.drawHighlightRing(center: Offset, radius: Float, color: Color, dimmed: Boolean) {
    val alpha = if (dimmed) 0.5f else 1f
    drawCircle(Color.Black.copy(alpha = 0.9f * alpha), radius = radius + 2.dp.toPx(), center = center, style = Stroke(width = 8.dp.toPx()))
    drawCircle(color.copy(alpha = color.alpha * alpha), radius = radius, center = center, style = Stroke(width = 4.5.dp.toPx()))
    drawCircle(Color.White.copy(alpha = 0.95f * alpha), radius = radius - 4.dp.toPx(), center = center, style = Stroke(width = 2.dp.toPx()))
}

private fun DrawScope.drawTurnArrow(center: Offset, radius: Float, clockwise: Boolean, color: Color) {
    val start = if (clockwise) 200f else -20f
    val sweep = if (clockwise) 250f else -250f
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)
    drawArc(
        color = Color.Black,
        startAngle = start,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round),
    )
    drawArc(
        color = color,
        startAngle = start,
        sweepAngle = sweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round),
    )
    val endDeg = start + sweep
    val rad = Math.toRadians(endDeg.toDouble())
    val tip = Offset(
        center.x + cos(rad).toFloat() * radius,
        center.y + sin(rad).toFloat() * radius,
    )
    val tx = if (clockwise) -sin(rad).toFloat() else sin(rad).toFloat()
    val ty = if (clockwise) cos(rad).toFloat() else -cos(rad).toFloat()
    val nx = -ty
    val ny = tx
    val head = 14.dp.toPx()
    val path = Path().apply {
        moveTo(tip.x + tx * head, tip.y + ty * head)
        lineTo(tip.x - tx * head * 0.35f + nx * head * 0.7f, tip.y - ty * head * 0.35f + ny * head * 0.7f)
        lineTo(tip.x - tx * head * 0.35f - nx * head * 0.7f, tip.y - ty * head * 0.35f - ny * head * 0.7f)
        close()
    }
    drawPath(path, Color.Black)
    val inner = Path().apply {
        val shrink = 0.72f
        moveTo(tip.x + tx * head * shrink, tip.y + ty * head * shrink)
        lineTo(
            tip.x - tx * head * 0.2f + nx * head * 0.48f,
            tip.y - ty * head * 0.2f + ny * head * 0.48f,
        )
        lineTo(
            tip.x - tx * head * 0.2f - nx * head * 0.48f,
            tip.y - ty * head * 0.2f - ny * head * 0.48f,
        )
        close()
    }
    drawPath(inner, color)
}

private fun DrawScope.drawAmountBadge(amount: String, center: Offset, ring: Float, viewWidth: Float) {
    if (amount.isBlank()) return
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        isFakeBoldText = true
        textSize = 20.dp.toPx()
        textAlign = android.graphics.Paint.Align.CENTER
    }
    val textWidth = paint.measureText(amount)
    val badgeW = textWidth + 18.dp.toPx()
    val badgeH = 30.dp.toPx()
    val gap = 10.dp.toPx()
    val placeRight = center.x + ring + badgeW + gap + 8.dp.toPx() < viewWidth
    val left = if (placeRight) center.x + ring + gap else center.x - ring - gap - badgeW
    val top = center.y - badgeH / 2f
    drawRoundRect(
        color = Color.Black,
        topLeft = Offset(left - 2.dp.toPx(), top - 2.dp.toPx()),
        size = Size(badgeW + 4.dp.toPx(), badgeH + 4.dp.toPx()),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
    )
    drawRoundRect(
        color = OverlayAmber,
        topLeft = Offset(left, top),
        size = Size(badgeW, badgeH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(7.dp.toPx(), 7.dp.toPx()),
    )
    paint.color = android.graphics.Color.BLACK
    val textY = top + badgeH / 2f - (paint.descent() + paint.ascent()) / 2f
    drawContext.canvas.nativeCanvas.drawText(amount, left + badgeW / 2f, textY, paint)
}

private fun DrawScope.drawOutlinedLabel(
    text: String,
    center: Offset,
    ring: Float,
    fill: Color,
    dimmed: Boolean,
    preferBelow: Boolean = false,
    extraBelow: Float = 0f,
) {
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        isFakeBoldText = true
        textSize = if (dimmed) 14.dp.toPx() else 17.dp.toPx()
        textAlign = android.graphics.Paint.Align.CENTER
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 5.dp.toPx()
        color = android.graphics.Color.BLACK
        alpha = if (dimmed) 140 else 255
    }
    val y = if (preferBelow) {
        center.y + ring + 22.dp.toPx() + extraBelow
    } else {
        center.y - ring - 8.dp.toPx()
    }
    val canvas = drawContext.canvas.nativeCanvas
    canvas.drawText(text, center.x, y, paint)
    paint.style = android.graphics.Paint.Style.FILL
    paint.color = android.graphics.Color.argb(
        (fill.alpha * 255).toInt(),
        (fill.red * 255).toInt(),
        (fill.green * 255).toInt(),
        (fill.blue * 255).toInt(),
    )
    canvas.drawText(text, center.x, y, paint)
}

@Composable
private fun BowlCallout(advice: GuideAdvice) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF3A2208))
            .padding(10.dp),
    ) {
        Text(advice.bowl.headline, color = OverlayAmber, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        if (advice.bowl.jetSummary.isNotBlank()) {
            Text(advice.bowl.jetSummary, color = OverlayMint, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        WhyTap("${advice.bowl.detail} ${advice.bowl.safety}", color = OverlayMuted, actionColor = OverlayAmber)
    }
}

private fun viewToNormalized(
    x: Float,
    y: Float,
    viewW: Float,
    viewH: Float,
    imgW: Float,
    imgH: Float,
): Pair<Float, Float> {
    val scale = max(viewW / imgW.coerceAtLeast(1f), viewH / imgH.coerceAtLeast(1f))
    val dx = (viewW - imgW * scale) / 2f
    val dy = (viewH - imgH * scale) / 2f
    val nx = ((x - dx) / scale) / (imgW - 1f).coerceAtLeast(1f)
    val ny = ((y - dy) / scale) / (imgH - 1f).coerceAtLeast(1f)
    return nx.coerceIn(0f, 1f) to ny.coerceIn(0f, 1f)
}

fun TuneUiState.toGuideInputs(): GuideInputs {
    val carb = when (settings.carbType) {
        CarbType.ADJUSTABLE_PILOT -> GuideCarbKind.ADJUSTABLE
        CarbType.NO_MIXTURE_SCREW -> GuideCarbKind.NO_MIXTURE
        CarbType.UNKNOWN -> GuideCarbKind.UNKNOWN
    }
    val phase = when (wizardStep) {
        WizardStep.SAFETY -> GuidePhase.SAFETY
        WizardStep.WARMUP -> GuidePhase.WARMUP
        WizardStep.CARB_ID -> GuidePhase.CARB_ID
        WizardStep.DIRECTION_LEARN -> GuidePhase.DIRECTION_LEARN
        WizardStep.IDLE_SPEED -> GuidePhase.IDLE_SPEED
        WizardStep.MIXTURE_SWEEP -> GuidePhase.MIXTURE_SWEEP
        WizardStep.LEAN_BEST -> GuidePhase.LEAN_BEST
        WizardStep.RESET_IDLE -> GuidePhase.RESET_IDLE
        WizardStep.WOT_CHECK -> GuidePhase.WOT_CHECK
        WizardStep.JETTING -> GuidePhase.JETTING
        WizardStep.DONE -> GuidePhase.DONE
    }
    val phaseForGuide = when (wizardStep) {
        WizardStep.SAFETY, WizardStep.WARMUP, WizardStep.CARB_ID, WizardStep.DONE -> GuidePhase.LIVE
        WizardStep.DIRECTION_LEARN -> GuidePhase.DIRECTION_LEARN
        else -> phase
    }
    return GuideInputs(
        carb = carb,
        phase = phaseForGuide,
        rpm = rpm,
        hunting = hunting,
        stabilityScore = stabilityScore,
        stabilityLabel = stabilityLabel,
        mixtureAtLimit = mixtureAtLimit,
        wizardTurns = wizardTurns,
        samples = wizardSamples.map { GuideSample(it.turnsFromStart, it.meanRpm, it.stabilityScore, it.label) },
        targetIdleRpm = 1800.0,
        governedWotRpm = settings.governedWotRpm.toDouble(),
        listening = listening,
        clockwiseLeans = MixtureDirection.effectiveClockwiseLeans(
            settings.mixtureScrewKind,
            settings.learnedClockwiseLeans,
        ),
        jetProfile = settings.jetProfile,
    )
}

@Composable
private fun JetChangeRow(state: TuneUiState, onLogJetChange: (String) -> Unit) {
    var draft by remember {
        mutableStateOf(state.settings.jetProfile.mainJet?.let {
            com.ryanbond.tuner212.dsp.guide.JetAdvisor.formatSize(it, state.settings.jetProfile.scale)
        } ?: "")
    }
    Text("Log the jet you installed so before/after RPM can be compared.", color = OverlayMuted, fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text("New main jet") },
            modifier = Modifier.weight(1f),
            singleLine = true,
        )
        Button(
            onClick = { onLogJetChange(draft) },
            enabled = draft.isNotBlank() && !state.pendingJetAfter,
            colors = ButtonDefaults.buttonColors(
                containerColor = OverlayAmber,
                contentColor = Color.Black,
                disabledContainerColor = Color(0xFF24303A),
                disabledContentColor = OverlayMuted,
            ),
        ) {
            Text("Log jet")
        }
    }
}

private fun directionStatus(state: TuneUiState): String {
    val leans = MixtureDirection.effectiveClockwiseLeans(
        state.settings.mixtureScrewKind,
        state.settings.learnedClockwiseLeans,
    )
    return when (leans) {
        true -> "Mixture: clockwise leans"
        false -> "Mixture: clockwise richens"
        null -> "Mixture direction unknown — learn it or set Fuel/Air in Setup"
    }
}

