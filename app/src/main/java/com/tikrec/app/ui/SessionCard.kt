package com.tikrec.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tikrec.app.data.RecordingSession

val Accent = Color(0xFFFF2D55)
val Accent2 = Color(0xFFFF6B9D)
private val TextDim = Color(0xFF8E8EAE)
private val SavedGreen = Color(0xFF30D158)
private val WarnAmber = Color(0xFFFFB020)

@Composable
fun SessionCard(
    session: RecordingSession,
    now: Long,
    onRec: () -> Unit,
    onStop: () -> Unit,
    onRemove: () -> Unit,
) {
    val status = session.status
    val recording = status == RecordingSession.Status.RECORDING
    val resolving = status == RecordingSession.Status.RESOLVING
    val stopping = status == RecordingSession.Status.STOPPING

    val borderColor = when (status) {
        RecordingSession.Status.RECORDING -> Accent
        RecordingSession.Status.STOPPING -> WarnAmber
        RecordingSession.Status.SAVED -> SavedGreen
        RecordingSession.Status.ERROR -> WarnAmber
        RecordingSession.Status.RESOLVING -> Color(0xFF3A355C)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xCC16122E)),
        border = BorderStroke(if (recording) 2.dp else 1.dp, borderColor),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (recording) PulsingDot() else Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(borderColor)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "@${session.username}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                StatusChip(status)
            }

            session.roomId?.let {
                Text("Room $it", color = TextDim, fontSize = 11.sp)
            }

            Spacer(Modifier.height(8.dp))

            when {
                recording || stopping -> {
                    Text(
                        text = formatElapsed(if (recording) now - session.startedAt else 0L),
                        color = if (recording) Accent else WarnAmber,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(formatSize(session.fileSize), color = TextDim, fontSize = 12.sp)
                }

                resolving -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Finding live stream…", color = TextDim, fontSize = 13.sp)
                }

                session.status == RecordingSession.Status.SAVED ->
                    Text(
                        "✔ Saved: ${session.savedTo} (${formatSize(session.fileSize)})",
                        color = SavedGreen,
                        fontSize = 13.sp,
                    )

                else -> Text(
                    session.error ?: "Failed",
                    color = WarnAmber,
                    fontSize = 13.sp,
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (recording || resolving || stopping) {
                    OutlinedButton(
                        onClick = onStop,
                        enabled = !stopping,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Accent),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Accent),
                    ) { Text("■ STOP", fontWeight = FontWeight.Bold) }
                } else {
                    Button(
                        onClick = onRec,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor = Color.White,
                        ),
                    ) { Text("● REC", fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = onRemove) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = TextDim)
                }
            }
        }
    }
}

@Composable
private fun StatusChip(status: RecordingSession.Status) {
    val (label, color) = when (status) {
        RecordingSession.Status.RESOLVING -> "FINDING" to TextDim
        RecordingSession.Status.RECORDING -> "● LIVE" to Accent
        RecordingSession.Status.STOPPING -> "SAVING" to WarnAmber
        RecordingSession.Status.SAVED -> "SAVED" to SavedGreen
        RecordingSession.Status.ERROR -> "ERROR" to WarnAmber
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PulsingDot() {
    val transition = rememberInfiniteTransition(label = "pulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "alpha",
    )
    Box(
        Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(Accent.copy(alpha = alpha))
    )
}

fun formatElapsed(ms: Long): String {
    val total = maxOf(0L, ms) / 1000
    return "%02d:%02d:%02d".format(total / 3600, (total % 3600) / 60, total % 60)
}

fun formatSize(bytes: Long): String = when {
    bytes >= (1L shl 30) -> "%.2f GB".format(bytes / 1e9)
    bytes >= (1L shl 20) -> "%.2f MB".format(bytes / 1e6)
    bytes >= 1024 -> "%.1f KB".format(bytes / 1e3)
    else -> "$bytes B"
}
