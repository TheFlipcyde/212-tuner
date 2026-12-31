package com.ryanbond.tuner212.ui

import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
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
import com.ryanbond.tuner212.camera.GuideOverlayPoint
import com.ryanbond.tuner212.camera.TfliteCarbDetector
import com.ryanbond.tuner212.data.CarbType
import com.ryanbond.tuner212.data.WizardStep
import com.ryanbond.tuner212.ui.theme.Amber
import com.ryanbond.tuner212.ui.theme.Bg
import com.ryanbond.tuner212.ui.theme.Danger
import com.ryanbond.tuner212.ui.theme.Mint
import com.ryanbond.tuner212.ui.theme.Muted
import com.ryanbond.tuner212.ui.theme.Surface
import com.ryanbond.tuner212.dsp.guide.CarbGuideAdvisor
import com.ryanbond.tuner212.dsp.guide.CarbLandmark
import com.ryanbond.tuner212.dsp.guide.GuideAdvice
import com.ryanbond.tuner212.dsp.guide.GuideCarbKind
import com.ryanbond.tuner212.dsp.guide.GuideInputs
import com.ryanbond.tuner212.dsp.guide.GuidePhase
import com.ryanbond.tuner212.dsp.guide.GuideSample
import com.ryanbond.tuner212.dsp.guide.ScrewAdvice
import com.ryanbond.tuner212.dsp.guide.TurnDirection
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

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
    val outline = remember {
        mutableStateMapOf(
            CarbLandmark.IDLE_SPEED to (0.34f to 0.42f),
            CarbLandmark.MIXTURE to (0.62f to 0.48f),
            CarbLandmark.BOWL to (0.50f to 0.78f),
        )
    }

    val advice = remember(state) { CarbGuideAdvisor.advise(state.toGuideInputs()) }
    val spin by rememberInfiniteTransition(label = "screw-spin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg),
    ) {
        LiveGuideStrip(state, onStartStop)
        if (!state.cameraGranted) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Camera permission is required for the carb guide.", color = Danger)
                Button(onClick = onRequestCameraPermission) { Text("Grant camera") }
            }
            return
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black),
        ) {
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
            GuideOverlay(
                overlay = overlay,
                outlineMode = outlineMode,
                outline = outline,
                advice = advice,
                spin = spin,
                frameWidth = frameSize.first,
                frameHeight = frameSize.second,
                showMixture = state.settings.carbType != CarbType.NO_MIXTURE_SCREW,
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
                Text(it, color = Danger, modifier = Modifier.align(Alignment.TopCenter).padding(8.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Surface)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(advice.summary, color = Amber, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(advice.directionNote, color = Muted, fontSize = 12.sp)
            Text(
                if (session.detectorReady) {
                    "Detector: ${session.detectorName} (automatic if confidence is high)"
                } else {
                    "Assisted mode: tap each screw, then hold the phone steady so tracking can follow."
                },
                color = Muted,
                fontSize = 12.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = markTarget == CarbLandmark.IDLE_SPEED && !outlineMode,
                    onClick = {
                        outlineMode = false
                        markTarget = CarbLandmark.IDLE_SPEED
                    },
                    label = { Text("Idle screw") },
                )
                if (state.settings.carbType != CarbType.NO_MIXTURE_SCREW) {
                    FilterChip(
                        selected = markTarget == CarbLandmark.MIXTURE && !outlineMode,
                        onClick = {
                            outlineMode = false
                            markTarget = CarbLandmark.MIXTURE
                        },
                        label = { Text("Mixture") },
                    )
                }
                FilterChip(
                    selected = markTarget == CarbLandmark.BOWL && !outlineMode,
                    onClick = {
                        outlineMode = false
                        markTarget = CarbLandmark.BOWL
                    },
                    label = { Text("Bowl") },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { outlineMode = !outlineMode }) {
                    Text(if (outlineMode) "Outline on" else "Align outline")
                }
                if (outlineMode) {
                    Button(
                        onClick = {
                            val points = outline
                                .filterKeys { state.settings.carbType != CarbType.NO_MIXTURE_SCREW || it != CarbLandmark.MIXTURE }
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
                    ) { Text("Lock outline") }
                }
                OutlinedButton(
                    onClick = {
                        session.clear()
                        overlay = emptyList()
                    },
                ) { Text("Clear marks") }
            }
            if (state.settings.carbType != CarbType.NO_MIXTURE_SCREW) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Mixture screw at limit", modifier = Modifier.weight(1f), color = Muted)
                    Switch(checked = state.mixtureAtLimit, onCheckedChange = onMixtureAtLimit)
                }
                Text(directionStatus(state), color = Mint, fontSize = 13.sp)
                if (state.learnPhase == com.ryanbond.tuner212.data.LearnPhase.IDLE ||
                    state.learnPhase == com.ryanbond.tuner212.data.LearnPhase.DONE
                ) {
                    OutlinedButton(onClick = onStartDirectionLearn) { Text("Learn mixture direction") }
                }
                if (state.learnNote.isNotBlank()) Text(state.learnNote, color = Amber, fontSize = 13.sp)
                if (state.learnPhase == com.ryanbond.tuner212.data.LearnPhase.WAIT_CLOCKWISE) {
                    Button(onClick = { onConfirmLearnTurn(1) }) { Text("I turned it 1/8 CW") }
                }
                if (state.learnPhase == com.ryanbond.tuner212.data.LearnPhase.WAIT_COUNTERCLOCKWISE) {
                    Button(onClick = { onConfirmLearnTurn(-1) }) { Text("I turned it 1/8 CCW") }
                }
                Text("If the camera cannot read the slot, confirm the turn:", color = Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onConfirmUserTurn(1) }) { Text("1/8 CW") }
                    OutlinedButton(onClick = { onConfirmUserTurn(-1) }) { Text("1/8 CCW") }
                    OutlinedButton(onClick = { onConfirmUserTurn(2) }) { Text("1/4 CW") }
                    OutlinedButton(onClick = { onConfirmUserTurn(-2) }) { Text("1/4 CCW") }
                }
                if (state.lastTurnNote.isNotBlank()) Text(state.lastTurnNote, color = Muted, fontSize = 12.sp)
            }
            if (advice.bowl.show) {
                BowlCallout(advice)
                JetChangeRow(state, onLogJetChange)
            } else {
                advice.idle.takeIf { it.active }?.let { ScrewLine(it) }
                advice.mixture?.takeIf { it.active }?.let { ScrewLine(it) }
            }
            overlay.filter { !it.locked }.forEach {
                Text("Lost ${labelFor(it.kind)} — tap it again.", color = Danger, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun LiveGuideStrip(state: TuneUiState, onStartStop: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                "${state.rpm?.roundToInt() ?: "----"} RPM",
                color = if (state.locked) Amber else Muted,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                "Stability ${state.stabilityScore}  ${state.stabilityLabel}",
                color = if (state.stabilityScore >= 70) Mint else Amber,
                fontSize = 14.sp,
            )
        }
        Button(
            onClick = onStartStop,
            colors = ButtonDefaults.buttonColors(containerColor = if (state.listening) Danger else Amber),
        ) {
            Text(if (state.listening) "STOP" else "LISTEN")
        }
    }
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
    advice: GuideAdvice,
    spin: Float,
    frameWidth: Int,
    frameHeight: Int,
    showMixture: Boolean,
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
                            .filter { showMixture || it != CarbLandmark.MIXTURE }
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

        val points = if (outlineMode) {
            outline
                .filterKeys { showMixture || it != CarbLandmark.MIXTURE }
                .map { (kind, pos) -> GuideOverlayPoint(kind, pos.first, pos.second, locked = true, score = 1f) }
        } else {
            overlay.filter { showMixture || it.kind != CarbLandmark.MIXTURE }
        }

        val labelPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 34f
            isFakeBoldText = true
            isAntiAlias = true
            setShadowLayer(6f, 0f, 0f, android.graphics.Color.BLACK)
        }

        points.forEach { point ->
            val center = toView(point.x, point.y)
            val color = when {
                !point.locked -> Danger
                point.kind == CarbLandmark.BOWL && advice.bowl.show -> Amber
                else -> Mint
            }
            drawCircle(color = color, radius = 46f, center = center, style = Stroke(width = 6f))
            val screw = screwAdviceFor(point.kind, advice)
            if (screw != null && screw.direction != TurnDirection.HOLD && point.locked) {
                val sweep = if (screw.direction == TurnDirection.CLOCKWISE) spin else -spin
                rotate(sweep, center) {
                    drawArc(
                        color = Amber,
                        startAngle = -40f,
                        sweepAngle = 240f,
                        useCenter = false,
                        topLeft = Offset(center.x - 62f, center.y - 62f),
                        size = Size(124f, 124f),
                        style = Stroke(width = 7f, cap = StrokeCap.Round),
                    )
                    drawLine(
                        color = Amber,
                        start = Offset(center.x + 40f, center.y - 46f),
                        end = Offset(center.x + 58f, center.y - 28f),
                        strokeWidth = 7f,
                        cap = StrokeCap.Round,
                    )
                }
            }
            val caption = buildString {
                append(labelFor(point.kind))
                if (screw != null && screw.direction != TurnDirection.HOLD) {
                    append("  ")
                    append(if (screw.direction == TurnDirection.CLOCKWISE) "CW " else "CCW ")
                    append(screw.turnsLabel)
                } else if (point.kind == CarbLandmark.BOWL && advice.bowl.show) {
                    append("  change jet")
                }
            }
            drawContext.canvas.nativeCanvas.drawText(caption, center.x + 52f, center.y - 18f, labelPaint)
        }
    }
}

@Composable
private fun BowlCallout(advice: GuideAdvice) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF3A2208))
            .padding(10.dp),
    ) {
        Text(advice.bowl.headline, color = Amber, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (advice.bowl.jetSummary.isNotBlank()) {
            Text(advice.bowl.jetSummary, color = Mint, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Text(advice.bowl.detail, color = Color.White, fontSize = 14.sp)
        Spacer(Modifier.height(4.dp))
        Text(advice.bowl.safety, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun ScrewLine(advice: ScrewAdvice) {
    val arrow = when (advice.direction) {
        TurnDirection.CLOCKWISE -> "clockwise"
        TurnDirection.COUNTERCLOCKWISE -> "counterclockwise"
        TurnDirection.HOLD -> "hold"
    }
    Text("${labelFor(advice.landmark)}: $arrow  ${advice.turnsLabel} — ${advice.action}", color = Mint, fontSize = 13.sp)
}

private fun screwAdviceFor(kind: CarbLandmark, advice: GuideAdvice): ScrewAdvice? = when (kind) {
    CarbLandmark.IDLE_SPEED -> advice.idle
    CarbLandmark.MIXTURE -> advice.mixture
    CarbLandmark.BOWL -> null
}

private fun labelFor(kind: CarbLandmark) = when (kind) {
    CarbLandmark.IDLE_SPEED -> "Idle speed"
    CarbLandmark.MIXTURE -> "Mixture"
    CarbLandmark.BOWL -> "Bowl / jet"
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
        clockwiseLeans = com.ryanbond.tuner212.dsp.guide.MixtureDirection.effectiveClockwiseLeans(
            settings.mixtureScrewKind,
            settings.learnedClockwiseLeans,
        ),
        jetProfile = settings.jetProfile,
    )
}

private fun directionStatus(state: TuneUiState): String {
    val leans = com.ryanbond.tuner212.dsp.guide.MixtureDirection.effectiveClockwiseLeans(
        state.settings.mixtureScrewKind,
        state.settings.learnedClockwiseLeans,
    )
    return when (leans) {
        true -> "Mixture: clockwise leans"
        false -> "Mixture: clockwise richens"
        null -> "Mixture direction unknown — learn it or set Fuel/Air in Setup"
    }
}

@Composable
private fun JetChangeRow(state: TuneUiState, onLogJetChange: (String) -> Unit) {
    var draft by remember {
        mutableStateOf(state.settings.jetProfile.mainJet?.let {
            com.ryanbond.tuner212.dsp.guide.JetAdvisor.formatSize(it, state.settings.jetProfile.scale)
        } ?: "")
    }
    Text("Log the jet you installed so before/after RPM can be compared.", color = Muted, fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text("New main jet") },
            modifier = Modifier.weight(1f),
            singleLine = true,
        )
        Button(onClick = { onLogJetChange(draft) }, enabled = draft.isNotBlank() && !state.pendingJetAfter) {
            Text("Log jet")
        }
    }
}
