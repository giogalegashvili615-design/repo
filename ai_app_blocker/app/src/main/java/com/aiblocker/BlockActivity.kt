package com.aiblocker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class BlockActivity : ComponentActivity() {
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); setIntent(i); recreate() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.init(this)
        val pkg = intent.getStringExtra("pkg") ?: ""
        val label = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault("This app")
        fun goHome() {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
        }
        setContent {
            BackHandler { goHome() }
            Column(
                Modifier.fillMaxSize().background(BG).padding(32.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("⛔", fontSize = 56.sp)
                Spacer(Modifier.height(16.dp))
                Text("$label is blocked", fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("Focus session or block time is active. Take a break, it’s worth it.", color = TX2, textAlign = TextAlign.Center)
                Spacer(Modifier.height(28.dp))
                Button(onClick = { goHome() }, colors = ButtonDefaults.buttonColors(containerColor = AC), modifier = Modifier.fillMaxWidth()) { Text("Back to home") }
                TextButton(onClick = {
                    Store.unlock(pkg); finish()
                    packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
                }) { Text("Unblock for 5 min", color = TX2) }
            }
        }
    }
}
