package com.ryanbond.tuner212.ui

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ryanbond.tuner212.dsp.training.QueueItem
import com.ryanbond.tuner212.dsp.training.TrainingConsent
import com.ryanbond.tuner212.ui.theme.Amber
import com.ryanbond.tuner212.ui.theme.Bg
import com.ryanbond.tuner212.ui.theme.Muted
import com.ryanbond.tuner212.ui.theme.tunerButtonColors
import com.ryanbond.tuner212.ui.theme.tunerOutlinedButtonColors
import org.json.JSONObject

@Composable
fun TrainingConsentScreen(
    consent: TrainingConsent,
    onAccept: (TrainingConsent) -> Unit,
    onDecline: () -> Unit,
) {
    var review by remember { mutableStateOf(consent.reviewBeforeUpload) }
    var cellular by remember { mutableStateOf(consent.allowCellular) }
    Column(
        Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Text("Help improve 212 Tuner", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Amber)
        Spacer(Modifier.height(8.dp))
        Text(
            "This is optional and off unless you turn it on. If you opt in, the app can collect short engine audio clips while it is measuring, and camera frames when you mark screws. Clips include the app’s RPM and stability estimates and any labels you add, such as idle smooth, hunting, rich, lean, a screw turn, jet size, or a tach reading.",
            color = Muted,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Audio can pick up voices and other sounds near the phone. Review each clip, trim it, or discard it before it is queued. Photos have location and other EXIF data removed. There is no account. The app uses a random install ID only. It does not collect contacts or other personal data.",
            color = Muted,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Uploads wait on this phone and go out on Wi-Fi unless you allow cellular. You can turn this off later in Setup, and Delete my contributions removes local files and asks the server to delete data for this install ID.",
            color = Muted,
        )
        Spacer(Modifier.height(12.dp))
        RowSwitch("Review each item before upload", review) { review = it }
        RowSwitch("Allow uploads on cellular", cellular) { cellular = it }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                onAccept(
                    consent.copy(
                        optedIn = true,
                        reviewBeforeUpload = review,
                        allowCellular = cellular,
                        closedTestPromptShown = true,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            colors = tunerButtonColors(),
        ) { Text("I agree — turn on contributions") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onDecline,
            modifier = Modifier.fillMaxWidth(),
            colors = tunerOutlinedButtonColors(),
        ) {
            Text("No thanks")
        }
    }
}

@Composable
fun TrainingReviewScreen(
    items: List<QueueItem>,
    onApprove: (QueueItem, String, ByteArray?) -> Unit,
    onDiscard: (String) -> Unit,
    onApproveAll: () -> Unit,
    onDiscardAll: () -> Unit,
    onClose: () -> Unit,
    payload: (String) -> ByteArray?,
) {
    val pending = items.filter { it.status == "pending_review" }
    Column(Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Review contributions", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Amber)
        Text(
            if (pending.isEmpty()) {
                "Nothing uploads until you approve it, unless you turned review off."
            } else {
                "${pending.size} item(s) waiting. Nothing uploads until you approve."
            },
            color = Muted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(12.dp))
        if (pending.isNotEmpty()) {
            Button(
                onClick = onApproveAll,
                modifier = Modifier.fillMaxWidth(),
                colors = tunerButtonColors(),
            ) {
                Text("Approve all ${pending.size}")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onDiscardAll,
                modifier = Modifier.fillMaxWidth(),
                colors = tunerOutlinedButtonColors(),
            ) {
                Text("Discard all ${pending.size}")
            }
            Spacer(Modifier.height(12.dp))
        }
        if (pending.isEmpty()) Text("No items waiting for review.", color = Muted)
        pending.forEach { item ->
            ReviewCard(item, payload, onApprove, onDiscard)
            Spacer(Modifier.height(12.dp))
        }
        OutlinedButton(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            colors = tunerOutlinedButtonColors(),
        ) { Text("Done") }
    }
}

@Composable
private fun ReviewCard(
    item: QueueItem,
    payload: (String) -> ByteArray?,
    onApprove: (QueueItem, String, ByteArray?) -> Unit,
    onDiscard: (String) -> Unit,
) {
    val meta = remember(item.id) { runCatching { JSONObject(item.metadataJson) }.getOrDefault(JSONObject()) }
    var label by remember { mutableStateOf(meta.optString("userLabel")) }
    var tach by remember { mutableStateOf(meta.optString("tachRpm")) }
    val duration = meta.optDouble("durationSec", 8.0).toFloat().coerceAtLeast(2f)
    var start by remember { mutableFloatStateOf(0f) }
    var end by remember { mutableFloatStateOf(duration) }
    Column(Modifier.fillMaxWidth().background(com.ryanbond.tuner212.ui.theme.Surface).padding(12.dp)) {
        Text(
            if (item.kind == "audio") "Engine audio clip" else "Carb camera frame",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            if (item.kind == "audio") {
                "May include voices. Trim or discard before upload. RPM ${meta.opt("estimatedRpm")} · ${meta.optString("stabilityLabel")}"
            } else {
                "Screw marks are saved as keypoints. Location data is stripped."
            },
            color = Muted,
            fontSize = 13.sp,
        )
        if (item.kind == "audio") {
            Text("Trim start ${"%.1f".format(start)} s", color = MaterialTheme.colorScheme.onSurface)
            Slider(value = start, onValueChange = { start = it.coerceAtMost(end - 1f) }, valueRange = 0f..duration)
            Text("Trim end ${"%.1f".format(end)} s", color = MaterialTheme.colorScheme.onSurface)
            Slider(value = end, onValueChange = { end = it.coerceAtLeast(start + 1f) }, valueRange = 0f..duration)
            RowChips(label) { label = it }
            OutlinedTextField(value = tach, onValueChange = { tach = it }, label = { Text("Optional tach RPM") }, modifier = Modifier.fillMaxWidth())
        }
        Button(
            onClick = {
                meta.put("userLabel", label)
                meta.put("tachRpm", tach)
                val trimmed = if (item.kind == "audio") {
                    payload(item.id)?.let { com.ryanbond.tuner212.dsp.training.WavAudio.trimWav(it, start.toDouble(), end.toDouble()) }
                } else {
                    null
                }
                onApprove(item, meta.toString(), trimmed)
            },
            modifier = Modifier.fillMaxWidth(),
            colors = tunerButtonColors(),
        ) { Text("Approve for upload") }
        OutlinedButton(
            onClick = { onDiscard(item.id) },
            modifier = Modifier.fillMaxWidth(),
            colors = tunerOutlinedButtonColors(),
        ) { Text("Discard") }
    }
}

@Composable
private fun RowChips(selected: String, onSelect: (String) -> Unit) {
    androidx.compose.foundation.layout.Row {
        listOf("idle smooth", "hunting", "rich", "lean").forEach { tag ->
            FilterChip(selected = selected == tag, onClick = { onSelect(tag) }, label = { Text(tag) }, modifier = Modifier.padding(end = 4.dp))
        }
    }
}

@Composable
fun TrainingContributionsScreen(
    items: List<QueueItem>,
    onDeleteAll: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Bg).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("My contributions", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Amber)
        Text("Local queue and uploaded items for this install ID.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        if (items.isEmpty()) Text("No contributions yet.", color = Muted)
        items.forEach { item ->
            Text("${item.kind} · ${item.status} · ${item.id.take(8)}", color = Muted)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onDeleteAll,
            modifier = Modifier.fillMaxWidth(),
            colors = tunerButtonColors(),
        ) { Text("Delete my contributions") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth(),
            colors = tunerOutlinedButtonColors(),
        ) { Text("Close") }
    }
}

@Composable
private fun RowSwitch(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
