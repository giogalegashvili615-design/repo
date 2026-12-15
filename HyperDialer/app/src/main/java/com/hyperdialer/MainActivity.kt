package com.hyperdialer

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.hyperdialer.telecom.CallManager
import com.hyperdialer.ui.screens.DialerRoot
import com.hyperdialer.ui.theme.HyperDialerTheme

class MainActivity : ComponentActivity() {
    private var initialNumber by androidx.compose.runtime.mutableStateOf("")
    private var openDialpad by androidx.compose.runtime.mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        initialNumber = readNumber(intent)
        openDialpad = intent?.action == Intent.ACTION_DIAL || intent?.getBooleanExtra("showDialpad", false) == true
        setContent {
            HyperDialerTheme {
                DialerRoot(
                    initialNumber = initialNumber,
                    openDialpadInitially = openDialpad,
                    onNumberConsumed = { initialNumber = "" },
                    onDialpadOpenConsumed = { openDialpad = false },
                    onPlaceCall = { number, account ->
                        if (!CallPermission.hasCallPermission(this) || !CallManager.placeCall(this, number, account)) {
                            runCatching {
                                startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", number, null)))
                            }
                        }
                    },
                    onRequestDialerRole = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val roleManager = getSystemService(RoleManager::class.java)
                            if (roleManager?.isRoleAvailable(RoleManager.ROLE_DIALER) == true &&
                                !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
                            ) {
                                startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER), REQUEST_DIALER_ROLE)
                            }
                        } else {
                            runCatching { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
                        }
                    },
                    isDialerRoleHeld = {
                        isDefaultPhoneApp()
                    },
                    voicemailNumber = {
                        runCatching { getSystemService(TelephonyManager::class.java)?.voiceMailNumber }.getOrNull()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        initialNumber = readNumber(intent)
        openDialpad = intent.action == Intent.ACTION_DIAL || intent.getBooleanExtra("showDialpad", false)
    }

    private fun readNumber(intent: Intent?): String =
        intent?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
            ?: intent?.getStringExtra(Intent.EXTRA_PHONE_NUMBER).orEmpty()

    private fun isDefaultPhoneApp(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true
    } else {
        packageManager.resolveActivity(Intent(Intent.ACTION_DIAL), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == packageName
    }

    companion object { private const val REQUEST_DIALER_ROLE = 422 }
}
