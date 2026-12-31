package com.ryanbond.tuner212

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ryanbond.tuner212.feedback.FeedbackMailer
import com.ryanbond.tuner212.ui.FeedbackScreen
import com.ryanbond.tuner212.ui.TrainingConsentScreen
import com.ryanbond.tuner212.ui.TrainingContributionsScreen
import com.ryanbond.tuner212.ui.TrainingReviewScreen
import com.ryanbond.tuner212.ui.TunerRoot
import com.ryanbond.tuner212.ui.theme.TunerTheme

class MainActivity : ComponentActivity() {
    private val viewModel: TuneViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TunerTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    viewModel.onPermissionResult(granted)
                }
                val cameraLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    viewModel.onCameraPermissionResult(granted)
                }
                var screenshotUri by remember { mutableStateOf<Uri?>(null) }
                val screenshotLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.GetContent(),
                ) { uri ->
                    screenshotUri = uri
                }

                LaunchedEffect(Unit) {
                    viewModel.offerCrashPromptIfNeeded()
                    viewModel.offerTrainingPromptIfNeeded()
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    viewModel.onPermissionResult(granted)
                    if (!granted) {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    val cameraGranted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.CAMERA,
                    ) == PackageManager.PERMISSION_GRANTED
                    viewModel.onCameraPermissionResult(cameraGranted)
                }

                LaunchedEffect(state.tab, state.cameraGranted) {
                    if (state.tab == com.ryanbond.tuner212.data.AppTab.CAMERA && !state.cameraGranted) {
                        cameraLauncher.launch(Manifest.permission.CAMERA)
                    }
                }

                LaunchedEffect(state.listening, state.tab) {
                    if (state.listening || state.tab == com.ryanbond.tuner212.data.AppTab.CAMERA) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                if (state.showTrainingConsent) {
                    TrainingConsentScreen(
                        consent = state.trainingConsent,
                        onAccept = viewModel::acceptTraining,
                        onDecline = viewModel::declineTraining,
                    )
                } else if (state.showTrainingReview) {
                    TrainingReviewScreen(
                        items = state.trainingItems,
                        onApprove = viewModel::approveTraining,
                        onDiscard = viewModel::discardTraining,
                        onApproveAll = viewModel::approveAllPendingTraining,
                        onDiscardAll = viewModel::discardAllPendingTraining,
                        onClose = viewModel::closeTrainingReview,
                        payload = viewModel::trainingPayload,
                    )
                } else if (state.showTrainingContributions) {
                    TrainingContributionsScreen(
                        items = state.trainingItems,
                        onDeleteAll = viewModel::deleteTrainingData,
                        onClose = viewModel::closeTrainingContributions,
                    )
                } else if (state.showFeedback) {
                    FeedbackScreen(
                        fromCrash = state.feedbackFromCrash,
                        screenshot = screenshotUri,
                        onPickScreenshot = { screenshotLauncher.launch("image/*") },
                        onClearScreenshot = { screenshotUri = null },
                        onCancel = {
                            screenshotUri = null
                            viewModel.dismissFeedback()
                        },
                        onSend = { happened, expected ->
                            val ok = FeedbackMailer.send(
                                context = this@MainActivity,
                                kind = if (state.feedbackFromCrash) "crash report" else "feedback",
                                happened = happened,
                                expected = expected,
                                settings = state.settings,
                                lastSession = state.sessions.firstOrNull(),
                                crashTrace = viewModel.lastCrashTrace(),
                                recentLogs = viewModel.appLog().snapshot(),
                                screenshot = screenshotUri,
                            )
                            if (ok) {
                                viewModel.appLog().add("Opened feedback email chooser")
                                if (state.feedbackFromCrash || viewModel.lastCrashTrace() != null) {
                                    viewModel.clearCrashAfterReport()
                                } else {
                                    viewModel.dismissFeedback()
                                }
                                screenshotUri = null
                            } else {
                                Toast.makeText(
                                    this@MainActivity,
                                    "No email app is available to send feedback.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                    )
                } else TunerRoot(
                    state = state,
                    onStartStop = {
                        if (!state.micGranted && !state.settings.demoMode) {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            viewModel.toggleListening()
                        }
                    },
                    onRequestPermission = {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onRequestCameraPermission = {
                        cameraLauncher.launch(Manifest.permission.CAMERA)
                    },
                    onSelectTab = viewModel::selectTab,
                    onSettings = viewModel::updateSettings,
                    onWizard = viewModel::updateWizard,
                    onRecordWizardSample = viewModel::recordWizardSample,
                    onSaveSessionNote = viewModel::saveCurrentReading,
                    onClearLog = viewModel::clearLog,
                    onSelectSession = viewModel::selectSession,
                    onMixtureAtLimit = viewModel::setMixtureAtLimit,
                    onStartDirectionLearn = viewModel::startDirectionLearn,
                    onConfirmLearnTurn = viewModel::confirmLearnTurn,
                    onConfirmUserTurn = viewModel::confirmUserTurn,
                    onCameraMeasuredTurn = viewModel::onCameraMeasuredTurn,
                    onLogJetChange = viewModel::logJetChange,
                    onOpenFeedback = { viewModel.openFeedback(fromCrash = false) },
                    onOpenCrashFeedback = { viewModel.openFeedback(fromCrash = true) },
                    onDismissCrashPrompt = viewModel::dismissCrashPrompt,
                    onOpenTrainingConsent = viewModel::openTrainingConsent,
                    onDismissTrainingPrompt = viewModel::dismissTrainingPrompt,
                    onTrainingConsentChange = viewModel::updateTrainingConsent,
                    onOpenTrainingReview = viewModel::openTrainingReview,
                    onOpenTrainingContributions = viewModel::openTrainingContributions,
                    onSaveTrainingClip = { viewModel.saveTrainingClip() },
                    onTrainingMark = viewModel::offerTrainingImage,
                    onTrainingOutline = { jpeg, width, height, marks ->
                        viewModel.offerTrainingOutline(jpeg, width, height, marks)
                    },
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.stopListening()
    }
}
