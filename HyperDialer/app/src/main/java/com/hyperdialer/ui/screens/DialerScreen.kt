package com.hyperdialer.ui.screens

import android.content.Context
import android.telecom.PhoneAccountHandle
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.hyperdialer.data.CallLogItem
import com.hyperdialer.data.CallLogRepository
import com.hyperdialer.data.ContactItem
import com.hyperdialer.data.ContactsRepository
import com.hyperdialer.data.PhoneAccountOption
import com.hyperdialer.data.T9Matcher
import com.hyperdialer.telecom.CallManager
import com.hyperdialer.ui.components.ContactAvatar
import com.hyperdialer.ui.components.GlassPanel
import com.hyperdialer.ui.components.T9Keypad
import com.hyperdialer.ui.theme.Emerald
import com.hyperdialer.ui.theme.MissedRed
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MainTab { Recents, Contacts }

@Composable
fun DialerScreen(
    initialNumber: String,
    openDialpadInitially: Boolean,
    onNumberConsumed: () -> Unit,
    onDialpadOpenConsumed: () -> Unit,
    hasCallLogPermission: Boolean,
    hasContactsPermission: Boolean,
    hasCallPermission: Boolean,
    hasPhoneStatePermission: Boolean,
    permissionsMissing: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    roleHeld: Boolean,
    onRequestRole: () -> Unit,
    voicemailNumber: () -> String?,
    onPlaceCall: (String, PhoneAccountHandle?) -> Unit,
    context: Context,
) {
    var tab by remember { mutableStateOf(MainTab.Recents) }
    var query by remember { mutableStateOf("") }
    var dialed by remember { mutableStateOf("") }
    var dialpadVisible by remember { mutableStateOf(openDialpadInitially) }
    var selectedCall by remember { mutableStateOf<CallLogItem?>(null) }
    var contacts by remember { mutableStateOf(emptyList<ContactItem>()) }
    var calls by remember { mutableStateOf(emptyList<CallLogItem>()) }
    var accountOptions by remember { mutableStateOf(emptyList<PhoneAccountOption>()) }
    val hazeState = rememberHazeState()
    val haptics = LocalHapticFeedback.current
    var refreshId by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshId++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(initialNumber) {
        if (initialNumber.isNotBlank()) {
            dialed = initialNumber
            dialpadVisible = true
            onNumberConsumed()
        }
    }
    LaunchedEffect(openDialpadInitially) {
        if (openDialpadInitially) {
            dialpadVisible = true
            onDialpadOpenConsumed()
        }
    }
    LaunchedEffect(hasContactsPermission, hasCallLogPermission, hasPhoneStatePermission, refreshId) {
        contacts = if (hasContactsPermission) withContext(Dispatchers.IO) {
            runCatching { ContactsRepository(context.contentResolver).loadContacts() }.getOrDefault(emptyList())
        } else emptyList()
        val loadedAccounts = if (hasPhoneStatePermission) withContext(Dispatchers.IO) {
            CallManager.phoneAccounts(context)
        } else emptyList()
        accountOptions = loadedAccounts
        calls = if (hasCallLogPermission) withContext(Dispatchers.IO) {
            runCatching {
                CallLogRepository(context.contentResolver).loadRecent(accountLabels = loadedAccounts.associate { it.id to it.label })
            }.getOrDefault(emptyList())
        } else emptyList()
    }

    val t9Matches = remember(dialed, contacts) { T9Matcher.match(contacts, dialed).take(5) }
    val filteredContacts = remember(query, contacts) {
        if (query.isBlank()) contacts else contacts.filter {
            it.name.contains(query, ignoreCase = true) || it.number.contains(query, ignoreCase = true)
        }
    }

    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().hazeSource(hazeState),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 18.dp, top = 16.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (tab == MainTab.Recents) "Recents" else "Contacts", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        if (tab == MainTab.Recents) "${calls.size} recent calls" else "${contacts.size} people",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { dialpadVisible = true }) {
                    Icon(Icons.Default.Dialpad, contentDescription = "Open dialpad", tint = MaterialTheme.colorScheme.primary)
                }
            }

            if (!roleHeld || !hasCallLogPermission || !hasContactsPermission || !hasCallPermission || !hasPhoneStatePermission || permissionsMissing) {
                PermissionStatusCard(
                    roleHeld = roleHeld,
                    hasCallLogPermission = hasCallLogPermission,
                    hasContactsPermission = hasContactsPermission,
                    hasCallPermission = hasCallPermission,
                    hasPhoneStatePermission = hasPhoneStatePermission,
                    permissionsMissing = permissionsMissing,
                    onRequestRole = onRequestRole,
                    onRequestPermissions = onRequestPermissions,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }

            if (tab == MainTab.Contacts) {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    placeholder = { Text("Search contacts") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.76f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
            }

            when (tab) {
                MainTab.Recents -> RecentsScreen(
                    calls = calls,
                    contacts = contacts,
                    onCall = { number -> placePhoneCall(number, accountOptions, onPlaceCall) },
                    onInfo = { selectedCall = it },
                    modifier = Modifier.weight(1f).padding(horizontal = 18.dp),
                )
                MainTab.Contacts -> ContactsScreen(
                    contacts = filteredContacts,
                    onCall = { number -> placePhoneCall(number, accountOptions, onPlaceCall) },
                    modifier = Modifier.weight(1f).padding(start = 18.dp, end = 10.dp),
                )
            }
        }

        FloatingNavigation(
            hazeState = hazeState,
            selectedTab = tab,
            onTab = { tab = it },
            onDialpad = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                dialpadVisible = true
            },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp).zIndex(1f),
        )

        AnimatedVisibility(
            visible = dialpadVisible,
            modifier = Modifier.align(Alignment.BottomCenter).zIndex(2f),
            enter = slideInVertically(spring(dampingRatio = 0.72f, stiffness = 350f)) { it } + fadeIn(spring(dampingRatio = 0.72f, stiffness = 350f)),
            exit = slideOutVertically(spring(dampingRatio = 0.72f, stiffness = 350f)) { it } + fadeOut(spring(dampingRatio = 0.72f, stiffness = 350f)),
        ) {
            DialpadSheet(
                hazeState = hazeState,
                number = dialed,
                matches = t9Matches,
                accounts = accountOptions,
                onDigit = { digit -> dialed += digit },
                onLongDigit = { digit ->
                    when (digit) {
                        "0" -> dialed += "+"
                        "1" -> {
                            val voicemail = voicemailNumber()
                            if (!voicemail.isNullOrBlank()) placePhoneCall(voicemail, accountOptions, onPlaceCall)
                            else Toast.makeText(context, "Voicemail number is not available for this SIM", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onBackspace = { dialed = dialed.dropLast(1) },
                onClear = { dialed = "" },
                onClose = { dialpadVisible = false },
                onCall = { account -> if (dialed.isNotBlank()) placePhoneCall(dialed, accountOptions, onPlaceCall, account) },
                onMatchCall = { contact -> placePhoneCall(contact.number, accountOptions, onPlaceCall) },
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding(),
            )
        }
    }

    selectedCall?.let { call ->
        CallDetailsDialog(call, onDismiss = { selectedCall = null }, onCall = {
            selectedCall = null
            placePhoneCall(call.number, accountOptions, onPlaceCall)
        })
    }
}

private fun placePhoneCall(
    number: String,
    accounts: List<PhoneAccountOption>,
    onPlaceCall: (String, PhoneAccountHandle?) -> Unit,
    account: PhoneAccountOption? = null,
) {
    if (number.isNotBlank()) onPlaceCall(number, account?.handle ?: accounts.firstOrNull()?.handle)
}

@Composable
private fun PermissionStatusCard(
    roleHeld: Boolean,
    hasCallLogPermission: Boolean,
    hasContactsPermission: Boolean,
    hasCallPermission: Boolean,
    hasPhoneStatePermission: Boolean,
    permissionsMissing: Boolean,
    onRequestRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(horizontal = 15.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Finish setting up your dialer", style = MaterialTheme.typography.titleSmall)
            Text(
                when {
                    !roleHeld -> "Set Hyper Dialer as your default phone app to manage calls."
                    !hasCallLogPermission || !hasContactsPermission || !hasCallPermission || !hasPhoneStatePermission || permissionsMissing ->
                        "Allow call log, contacts, phone, and notification access to enable the full dialer."
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!roleHeld) TextButton(onClick = onRequestRole) { Text("Set as default") }
                if (!hasCallLogPermission || !hasContactsPermission || !hasCallPermission || !hasPhoneStatePermission || permissionsMissing) {
                    TextButton(onClick = onRequestPermissions) { Text("Allow access") }
                    TextButton(onClick = onOpenAppSettings) { Text("App settings") }
                }
            }
        }
    }
}

@Composable
private fun FloatingNavigation(
    hazeState: HazeState,
    selectedTab: MainTab,
    onTab: (MainTab) -> Unit,
    onDialpad: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassPanel(hazeState, modifier = Modifier.weight(1f).height(68.dp), radius = 36.dp, tint = Color.White.copy(alpha = 0.16f)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                NavItem("Recents", Icons.Default.History, selectedTab == MainTab.Recents) { onTab(MainTab.Recents) }
                NavItem("Contacts", Icons.Default.Contacts, selectedTab == MainTab.Contacts) { onTab(MainTab.Contacts) }
            }
        }
        Surface(
            onClick = onDialpad,
            modifier = Modifier.size(68.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 10.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Dialpad, contentDescription = "Open dialpad", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun NavItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        if (selected) Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun DialpadSheet(
    hazeState: HazeState,
    number: String,
    matches: List<ContactItem>,
    accounts: List<PhoneAccountOption>,
    onDigit: (String) -> Unit,
    onLongDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
    onCall: (PhoneAccountOption?) -> Unit,
    onMatchCall: (ContactItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableStateOf(0f) }
    val offset by androidx.compose.animation.core.animateFloatAsState(dragOffset, spring(dampingRatio = 0.72f, stiffness = 350f), label = "dialpad-drag")
    GlassPanel(hazeState, modifier = modifier.offset { IntOffset(0, offset.toInt()) }, radius = 34.dp, tint = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().height(24.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, delta ->
                                change.consume()
                                dragging = true
                                dragOffset = (dragOffset + delta).coerceIn(-40f, size.height.toFloat())
                            },
                            onDragEnd = {
                                if (dragOffset > 60f) onClose()
                                dragOffset = 0f
                                dragging = false
                            },
                            onDragCancel = { dragOffset = 0f; dragging = false },
                        )
                    }
                    .clickable { if (!dragging) onClose() },
                contentAlignment = Alignment.Center,
            ) {
                Surface(Modifier.size(width = 42.dp, height = 5.dp), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f), shape = CircleShape) { }
            }
            Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    number.ifBlank { "Enter a number" },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp),
                    color = if (number.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (number.isNotBlank()) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .pointerInput(number) {
                                var longPress = false
                                detectTapGestures(
                                    onTap = { onBackspace() },
                                    onLongPress = { longPress = true; onClear() },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Backspace, contentDescription = "Delete last digit", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (matches.isNotEmpty()) {
                LazyColumn(Modifier.fillMaxWidth().height(100.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(matches, key = { "${it.id}-${it.number}" }) { contact ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { onMatchCall(contact) }.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ContactAvatar(contact.name, contact.photoUri, size = 38.dp)
                            Column(Modifier.weight(1f)) {
                                Text(contact.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(contact.number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Default.Call, contentDescription = "Call ${contact.name}", tint = Emerald)
                        }
                    }
                }
            }
            T9Keypad(onDigit = onDigit, onLongDigit = onLongDigit, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            if (accounts.size > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEachIndexed { index, account ->
                        Button(
                            onClick = { onCall(account) },
                            enabled = number.isNotBlank(),
                            modifier = Modifier.weight(1f).height(58.dp),
                            shape = RoundedCornerShape(30.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (index == 0) Emerald else MaterialTheme.colorScheme.primary),
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null)
                            Text(account.label, modifier = Modifier.padding(start = 7.dp), maxLines = 1)
                        }
                    }
                }
            } else {
                Button(
                    onClick = { onCall(accounts.firstOrNull()) },
                    enabled = number.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(0.58f).height(58.dp),
                    shape = RoundedCornerShape(30.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald, contentColor = Color.White),
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Text(if (accounts.firstOrNull() == null) "Call" else "Call  ·  ${accounts.first().label}", modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun CallDetailsDialog(call: CallLogItem, onDismiss: () -> Unit, onCall: () -> Unit) {
    val title = call.name?.takeIf(String::isNotBlank) ?: call.number.ifBlank { "Unknown caller" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(call.number.ifBlank { "Private number" }, style = MaterialTheme.typography.bodyLarge)
                Text(dateHeading(call.dateMillis) + " · " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(call.dateMillis)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${call.durationSeconds / 60} min ${call.durationSeconds % 60} sec", color = MaterialTheme.colorScheme.onSurfaceVariant)
                call.simLabel?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
        },
        confirmButton = { TextButton(onClick = onCall) { Text("Call") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
