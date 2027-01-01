package com.ryanbond.tuner212.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ryanbond.tuner212.BuildConfig
import com.ryanbond.tuner212.ui.theme.Amber
import com.ryanbond.tuner212.ui.theme.Bg
import com.ryanbond.tuner212.ui.theme.Muted
import com.ryanbond.tuner212.ui.theme.tunerButtonColors
import com.ryanbond.tuner212.ui.theme.tunerOutlinedButtonColors

@Composable
fun FeedbackScreen(
    fromCrash: Boolean,
    screenshot: Uri?,
    onPickScreenshot: () -> Unit,
    onClearScreenshot: () -> Unit,
    onCancel: () -> Unit,
    onSend: (happened: String, expected: String) -> Unit,
) {
    var happened by remember { mutableStateOf(if (fromCrash) "The app closed unexpectedly." else "") }
    var expected by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text(
            if (fromCrash) "Report the last crash" else "Report a bug / Send feedback",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Amber,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "This opens your email app. Nothing is uploaded automatically. " +
                "Review the draft, then send it yourself to ${BuildConfig.FEEDBACK_EMAIL}.",
            color = Muted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = happened,
            onValueChange = { happened = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("What happened?") },
            minLines = 3,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = expected,
            onValueChange = { expected = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("What did you expect?") },
            minLines = 3,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onPickScreenshot,
            modifier = Modifier.fillMaxWidth(),
            colors = tunerOutlinedButtonColors(),
        ) {
            Text(if (screenshot == null) "Attach a screenshot (optional)" else "Screenshot attached — pick another")
        }
        if (screenshot != null) {
            OutlinedButton(
                onClick = onClearScreenshot,
                modifier = Modifier.fillMaxWidth(),
                colors = tunerOutlinedButtonColors(),
            ) {
                Text("Remove screenshot")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "The email is pre-filled with app version, device model, Android version, " +
                "the current carb profile, recent log lines, the last session RPM/stability CSV, " +
                "and the last crash stack if one was saved.",
            color = Muted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onSend(happened, expected) },
            modifier = Modifier.fillMaxWidth(),
            enabled = happened.isNotBlank() || expected.isNotBlank() || fromCrash,
            colors = tunerButtonColors(),
        ) {
            Text("Open email app")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            colors = tunerOutlinedButtonColors(),
        ) {
            Text("Cancel")
        }
    }
}
