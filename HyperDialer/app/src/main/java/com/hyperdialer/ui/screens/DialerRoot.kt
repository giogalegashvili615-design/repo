package com.hyperdialer.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun DialerRoot(
    initialNumber: String,
    openDialpadInitially: Boolean,
    onNumberConsumed: () -> Unit,
    onDialpadOpenConsumed: () -> Unit,
    onPlaceCall: (String, android.telecom.PhoneAccountHandle?) -> Unit,
    onRequestDialerRole: () -> Unit,
    isDialerRoleHeld: () -> Boolean,
    voicemailNumber: () -> String?,
) {
    val permissionNames = remember {
        buildList {
            add(Manifest.permission.READ_CALL_LOG)
            add(Manifest.permission.WRITE_CALL_LOG)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val permissions = rememberMultiplePermissionsState(permissionNames)
    val context = LocalContext.current
    var roleHeld by remember { mutableStateOf(isDialerRoleHeld()) }
    var promptedForRole by remember { mutableStateOf(false) }
    var promptedForPermissions by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) roleHeld = isDialerRoleHeld()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!roleHeld && !promptedForRole) {
            promptedForRole = true
            onRequestDialerRole()
        }
    }
    LaunchedEffect(roleHeld) {
        if (roleHeld && !permissions.allPermissionsGranted && !promptedForPermissions) {
            promptedForPermissions = true
            permissions.launchMultiplePermissionRequest()
        }
    }

    Box(Modifier.fillMaxSize()) {
        DialerScreen(
            initialNumber = initialNumber,
            openDialpadInitially = openDialpadInitially,
            onNumberConsumed = onNumberConsumed,
            onDialpadOpenConsumed = onDialpadOpenConsumed,
            hasCallLogPermission = permissions.permissions.any { it.permission == Manifest.permission.READ_CALL_LOG && it.status.isGranted },
            hasContactsPermission = permissions.permissions.any { it.permission == Manifest.permission.READ_CONTACTS && it.status.isGranted },
            hasCallPermission = permissions.permissions.any { it.permission == Manifest.permission.CALL_PHONE && it.status.isGranted },
            hasPhoneStatePermission = permissions.permissions.any { it.permission == Manifest.permission.READ_PHONE_STATE && it.status.isGranted },
            permissionsMissing = !permissions.allPermissionsGranted,
            onRequestPermissions = { permissions.launchMultiplePermissionRequest() },
            onOpenAppSettings = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                }
            },
            roleHeld = roleHeld,
            onRequestRole = {
                promptedForRole = true
                onRequestDialerRole()
            },
            voicemailNumber = voicemailNumber,
            onPlaceCall = onPlaceCall,
            context = context,
        )
    }
}
