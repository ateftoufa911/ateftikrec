package com.tikrec.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tikrec.app.data.RecordingBus
import com.tikrec.app.data.RecordingSession
import com.tikrec.app.recorder.RecordingService
import com.tikrec.app.ui.Accent
import com.tikrec.app.ui.SessionCard
import kotlinx.coroutines.delay

private val BgGradient = Brush.verticalGradient(
    listOf(Color(0xFF0F0C29), Color(0xFF302B63), Color(0xFF24243E))
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AppScreen() }
    }
}

@Composable
fun AppScreen() {
    val context = LocalContext.current
    val sessions by RecordingBus.sessions.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(Modifier.fillMaxSize().background(BgGradient)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(18.dp))
            Text(
                "TikRec",
                color = Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                "TikTok Live Recorder — multi-stream",
                color = Color(0xFFB8B8D1),
                fontSize = 13.sp,
            )

            Spacer(Modifier.height(18.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("@username", color = Color(0xFF8E8EAE)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = Color(0xFF4A4570),
                        cursorColor = Accent,
                        focusedContainerColor = Color(0x331E1B3D),
                        unfocusedContainerColor = Color(0x331E1B3D),
                    ),
                )
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = {
                        val user = input.trim()
                            .removePrefix("@")
                            .filter { it.isLetterOrDigit() || it == '_' || it == '.' }
                        if (user.isNotEmpty()) {
                            ContextCompat.startForegroundService(
                                context,
                                RecordingService.startIntent(context, user)
                            )
                            input = ""
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color.White,
                    ),
                ) { Text("REC", fontWeight = FontWeight.Bold) }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "${sessions.count { it.status == RecordingSession.Status.RECORDING }} recording · ${sessions.size} total",
                color = Color(0xFF8E8EAE),
                fontSize = 12.sp,
            )

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(sessions, key = { it.id }) { s ->
                    SessionCard(
                        session = s,
                        now = now,
                        onRec = {
                            ContextCompat.startForegroundService(
                                context,
                                RecordingService.startIntent(context, s.username)
                            )
                        },
                        onStop = {
                            ContextCompat.startForegroundService(
                                context,
                                RecordingService.stopIntent(context, s.id)
                            )
                        },
                        onRemove = {
                            ContextCompat.startForegroundService(
                                context,
                                RecordingService.removeIntent(context, s.id)
                            )
                        },
                    )
                }
            }
        }
    }
}
