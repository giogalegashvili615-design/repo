package com.hyperdialer.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.provider.Settings
import android.net.Uri
import android.telecom.Call
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hyperdialer.MainActivity
import com.hyperdialer.data.CallNotes
import com.hyperdialer.data.VoiceMemoRecorder
import com.hyperdialer.data.ContactItem
import com.hyperdialer.data.ContactsRepository
import com.hyperdialer.telecom.CallManager
import com.hyperdialer.telecom.CallSnapshot
import com.hyperdialer.ui.components.ContactAvatar
import com.hyperdialer.ui.components.GlassPanel
import com.hyperdialer.ui.components.T9Keypad
import com.hyperdialer.ui.theme.Emerald
import com.hyperdialer.ui.theme.MissedRed
import androidx.core.content.FileProvider
import java.io.File
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun InCallScreen(onCallEnded: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val snapshot by CallManager.call.collectAsStateWithLifecycle()
    val hazeState = rememberHazeState()
    var contacts by remember { mutableStateOf(emptyList<ContactItem>()) }
    var muted by remember { mutableStateOf(CallManager.isMuted) }
    var speaker by remember { mutableStateOf(CallManager.isSpeaker) }
    val held = snapshot?.state == Call.STATE_HOLDING
    var showKeypad by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var dtmfInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            contacts = withContext(Dispatchers.IO) { ContactsRepository(context.contentResolver).loadContacts() }
        }
    }
    LaunchedEffect(snapshot) {
        if (snapshot == null) {
            delay(1800)
            if (CallManager.call.value == null) onCallEnded()
        }
    }
    ProximityScreenOff(context, snapshot?.state, speaker)

    val call = snapshot
    val person = remember(call, contacts) {
        call?.let { current ->
            contacts.firstOrNull { normalizePhone(it.number) == normalizePhone(current.number) }
        }
    }
    val name = person?.name ?: call?.number?.ifBlank { "Unknown caller" } ?: "Connecting…"
    val timer = rememberCallTimer(call)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1D2D48), MaterialTheme.colorScheme.background.copy(alpha = 0.96f), MaterialTheme.colorScheme.background),
                    ),
                )
                .hazeSource(hazeState),
        ) {
            ContactAvatar(
                name = name,
                photoUri = person?.photoUri,
                size = 420.dp,
                modifier = Modifier.align(Alignment.TopCenter).offset(y = (-70).dp).blur(62.dp).alpha(0.22f),
            )
        }
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(42.dp))
            Text(if (call?.state == Call.STATE_RINGING) "INCOMING CALL" else callStateTitle(call?.state), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 2.sp)
            Spacer(Modifier.height(36.dp))
            ContactAvatar(name, person?.photoUri, size = 152.dp)
            Spacer(Modifier.height(24.dp))
            Text(name, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center, maxLines = 2)
            if (person != null) {
                Text(call?.number.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)) {
                    Text(call?.accountLabel ?: "SIM", modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium)
                }
                if (timer.isNotBlank()) {
                    Text(timer, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.secondary)
                }
            }

            Spacer(Modifier.weight(1f))

            if (call?.state == Call.STATE_RINGING) {
                IncomingCallControls(
                    onAnswer = { CallManager.answer() },
                    onDecline = { CallManager.decline() },
                    view = view,
                )
            } else {
                AnimatedVisibility(showKeypad, enter = fadeIn(spring(dampingRatio = 0.72f, stiffness = 350f)), exit = fadeOut(spring(dampingRatio = 0.72f, stiffness = 350f))) {
                    GlassPanel(hazeState = hazeState, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), radius = 32.dp, tint = Color.White.copy(alpha = 0.12f)) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (dtmfInput.isNotEmpty()) Text(dtmfInput, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
                            T9Keypad(
                                onDigit = { digit ->
                                    dtmfInput += digit
                                    digit.firstOrNull()?.let { pressedDigit -> CallManager.sendDtmf(pressedDigit) }
                                },
                                onLongDigit = {},
                            )
                        }
                    }
                }
                if (!showKeypad) {
                    ActiveCallControls(
                        hazeState = hazeState,
                        muted = muted,
                        speaker = speaker,
                        held = held,
                        keypad = showKeypad,
                        onMute = { muted = CallManager.toggleMute() },
                        onKeypad = { showKeypad = !showKeypad },
                        onSpeaker = { speaker = CallManager.toggleSpeaker() },
                        onAddCall = {
                            context.startActivity(Intent(context, MainActivity::class.java).apply {
                                action = Intent.ACTION_DIAL
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                putExtra("showDialpad", true)
                            })
                        },
                        onHold = { CallManager.toggleHold() },
                        onNotes = { showNotes = true },
                    )
                }
                Spacer(Modifier.height(20.dp))
                IconButton(
                    onClick = { CallManager.hangup() },
                    modifier = Modifier.size(76.dp).clip(CircleShape).background(MissedRed),
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = "End call", tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (showNotes) {
        CallNotesDialog(context, call?.number.orEmpty(), onDismiss = { showNotes = false })
    }
}

@Composable
private fun ActiveCallControls(
    hazeState: HazeState,
    muted: Boolean,
    speaker: Boolean,
    held: Boolean,
    keypad: Boolean,
    onMute: () -> Unit,
    onKeypad: () -> Unit,
    onSpeaker: () -> Unit,
    onAddCall: () -> Unit,
    onHold: () -> Unit,
    onNotes: () -> Unit,
) {
    GlassPanel(hazeState = hazeState, modifier = Modifier.fillMaxWidth(), radius = 32.dp, tint = Color.White.copy(alpha = 0.14f)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CallControl("Mute", if (muted) Icons.Default.MicOff else Icons.Default.Mic, muted, onMute, Modifier.weight(1f))
                CallControl("Keypad", Icons.Default.Dialpad, keypad, onKeypad, Modifier.weight(1f))
                CallControl("Speaker", Icons.Default.Speaker, speaker, onSpeaker, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CallControl("Add call", Icons.Default.Add, false, onAddCall, Modifier.weight(1f))
                CallControl(if (held) "Resume" else "Hold", Icons.Default.Pause, held, onHold, Modifier.weight(1f))
                CallControl("Notes", Icons.Default.Notes, false, onNotes, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CallControl(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(88.dp),
        shape = RoundedCornerShape(25.dp),
        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.34f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.38f),
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun IncomingCallControls(onAnswer: () -> Unit, onDecline: () -> Unit, view: android.view.View) {
    var dragY by remember { mutableFloatStateOf(0f) }
    val offset by animateFloatAsState(dragY, spring(dampingRatio = 0.72f, stiffness = 350f), label = "answer-swipe")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Box(
            Modifier.fillMaxWidth().height(82.dp)
                .offset { IntOffset(0, offset.roundToInt()) }
                .clip(RoundedCornerShape(42.dp))
                .background(Emerald)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onVerticalDrag = { change, delta ->
                            change.consume()
                            dragY = (dragY + delta).coerceIn(-125f, 45f)
                        },
                        onDragEnd = {
                            if (dragY < -65f) {
                                view.performHapticFeedback(
                                    if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
                                    else HapticFeedbackConstants.VIRTUAL_KEY,
                                )
                                onAnswer()
                            }
                            dragY = 0f
                        },
                        onDragCancel = { dragY = 0f },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                Text("Swipe up to answer", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f).height(58.dp), shape = RoundedCornerShape(30.dp)) {
                Icon(Icons.Default.CallEnd, contentDescription = null, tint = MissedRed)
                Text("Decline", modifier = Modifier.padding(start = 8.dp))
            }
            FilledTonalButton(onClick = onAnswer, modifier = Modifier.weight(1f).height(58.dp), shape = RoundedCornerShape(30.dp)) {
                Icon(Icons.Default.Phone, contentDescription = null, tint = Emerald)
                Text("Answer", modifier = Modifier.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
@OptIn(ExperimentalPermissionsApi::class)
private fun CallNotesDialog(context: Context, number: String, onDismiss: () -> Unit) {
    val key = remember(number) { CallNotes.keyFor(number) }
    val store = remember(context) { CallNotes(context.applicationContext) }
    val recorder = remember(context) { VoiceMemoRecorder(context.applicationContext) }
    val microphone = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
    var note by remember(key) { mutableStateOf(store.read(key)) }
    var recording by remember { mutableStateOf(false) }
    var recordingMessage by remember { mutableStateOf("") }
    var savedMemo by remember { mutableStateOf<File?>(null) }
    DisposableEffect(recorder) {
        onDispose { if (recorder.isRecording()) recorder.stop() }
    }
    AlertDialog(
        onDismissRequest = {
            if (recording) recorder.stop()
            onDismiss()
        },
        title = { Text("Call notes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Saved on this device for $number", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextField(value = note, onValueChange = { note = it }, minLines = 4, maxLines = 8, placeholder = { Text("Add a reminder or summary…") })
                Text("Android does not expose carrier call audio to ordinary apps. These notes are private to this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalButton(
                    onClick = {
                        if (!microphone.status.isGranted) {
                            microphone.launchPermissionRequest()
                        } else if (recording) {
                            val file = recorder.stop()
                            recording = false
                            savedMemo = file
                            recordingMessage = if (file != null) "Voice memo saved on this device." else "The voice memo could not be saved."
                        } else {
                            runCatching { recorder.start() }
                                .onSuccess { recording = true; recordingMessage = "Recording microphone audio only; call audio is not captured." }
                                .onFailure { recordingMessage = "Microphone recording could not start on this device." }
                        }
                    },
                ) {
                    Icon(Icons.Default.FiberManualRecord, contentDescription = null, tint = if (recording) MissedRed else MaterialTheme.colorScheme.primary)
                    Text(if (recording) "Stop voice memo" else if (microphone.status.isGranted) "Voice memo" else "Allow mic for voice memo", modifier = Modifier.padding(start = 8.dp))
                }
                if (!microphone.status.isGranted) {
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                        }
                    }) { Text("Microphone settings") }
                }
                if (recordingMessage.isNotBlank()) Text(recordingMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                savedMemo?.let { file ->
                    TextButton(onClick = {
                        runCatching {
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                type = "audio/mp4"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }, "Share voice memo"))
                        }
                    }) { Text("Share voice memo") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (recording) recorder.stop()
                store.save(key, note)
                onDismiss()
            }) { Text("Save notes") }
        },
        dismissButton = {
            TextButton(onClick = {
                if (recording) recorder.stop()
                onDismiss()
            }) { Text("Close") }
        },
    )
}

@Composable
private fun rememberCallTimer(call: CallSnapshot?): String {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(call?.call, call?.state) {
        while (call?.state == Call.STATE_ACTIVE || call?.state == Call.STATE_HOLDING) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val currentCall = call ?: return ""
    val connectedAt = currentCall.connectedAtMillis ?: return ""
    if (currentCall.state != Call.STATE_ACTIVE && currentCall.state != Call.STATE_HOLDING) return ""
    val seconds = ((now - connectedAt) / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
private fun ProximityScreenOff(context: Context, callState: Int?, speaker: Boolean) {
    DisposableEffect(context, callState, speaker) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val lock = runCatching {
            power?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "HyperDialer:Proximity")?.apply { setReferenceCounted(false) }
        }.getOrNull()
        val canUse = (callState == Call.STATE_ACTIVE || callState == Call.STATE_HOLDING) && !speaker
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val near = event.values.firstOrNull()?.let { it < (sensor?.maximumRange ?: 0f) } == true
                runCatching {
                    val activeLock = lock
                    if (near && canUse && activeLock != null && !activeLock.isHeld) activeLock.acquire()
                    else if ((!near || !canUse) && activeLock != null && activeLock.isHeld) activeLock.release()
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null && canUse) manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose {
            manager?.unregisterListener(listener)
            runCatching { lock?.let { if (it.isHeld) it.release() } }
        }
    }
}

private fun callStateTitle(state: Int?): String = when (state) {
    Call.STATE_ACTIVE -> "CONNECTED"
    Call.STATE_DIALING, Call.STATE_CONNECTING -> "CALLING"
    Call.STATE_HOLDING -> "ON HOLD"
    Call.STATE_DISCONNECTING -> "ENDING CALL"
    else -> "PHONE CALL"
}

private fun normalizePhone(number: String): String = number.filter(Char::isDigit).takeLast(10)
