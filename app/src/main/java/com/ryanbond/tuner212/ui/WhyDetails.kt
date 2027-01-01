package com.ryanbond.tuner212.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.ryanbond.tuner212.ui.theme.Muted

@Composable
fun WhyTap(text: String) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        TextButton(onClick = { open = !open }) {
            Text(if (open) "Hide" else "Why?")
        }
        if (open) Text(text, color = Muted, fontSize = 13.sp)
    }
}

@Composable
fun DetailsBlock(lines: List<String>) {
    if (lines.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        TextButton(onClick = { open = !open }) {
            Text(if (open) "Hide details" else "Details")
        }
        if (open) {
            lines.forEach { line ->
                Text(line, color = Muted, fontSize = 13.sp)
            }
        }
    }
}
