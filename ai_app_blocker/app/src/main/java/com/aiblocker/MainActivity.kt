package com.aiblocker

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay

val BG = Color(0xFFF2F3F7); val AC = Color(0xFF2F7BFF); val AC2 = Color(0xFF6A5CFF); val TX2 = Color(0xFF8A8D98)
val GRAD = Brush.linearGradient(listOf(AC, AC2))

data class AppItem(val pkg: String, val label: String, val icon: ImageBitmap?)

fun loadApps(c: Context): List<AppItem> {
    val pm = c.packageManager
    val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(q, 0).map { it.activityInfo.packageName }.distinct()
        .filter { it != c.packageName }
        .map { p ->
            AppItem(p, pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString(),
                runCatching { pm.getApplicationIcon(p).toBitmap(96, 96).asImageBitmap() }.getOrNull())
        }.sortedBy { it.label.lowercase() }
}

fun serviceOn(c: Context) =
    (Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "").contains(c.packageName + "/")

fun hm(m: Int) = "%02d:%02d".format(m / 60, m % 60)
fun dayTxt(d: Int) = when (d) {
    127 -> "Every day"; 31 -> "Weekdays"; 96 -> "Weekends"
    else -> listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").filterIndexed { i, _ -> ((d shr i) and 1) == 1 }.joinToString(", ")
}

/** Simple on-device "AI": turns a sentence into rules. Swap for a Claude API call if you want real NLU. */
fun aiApply(c: Context, apps: List<AppItem>, q: String): String {
    val t = q.lowercase()
    val cats = buildSet {
        if ("social" in t || "insta" in t || "tiktok" in t) add(ApplicationInfo.CATEGORY_SOCIAL)
        if ("game" in t) add(ApplicationInfo.CATEGORY_GAME)
        if ("video" in t || "youtube" in t || "netflix" in t) add(ApplicationInfo.CATEGORY_VIDEO)
    }
    val targets = (apps.filter { Store.category(c, it.pkg) in cats } + apps.filter { it.label.lowercase() in t }).distinct()
    if (targets.isEmpty()) return "I couldn’t match any apps for “$q”"
    val s = when {
        "night" in t -> Sched(true, 1320, 420, 127)
        "weekday" in t -> Sched(true, 540, 1020, 31)
        "work" in t || "study" in t -> Sched(true, 540, 1020, 127)
        else -> null
    }
    targets.forEach { Store.set(it.pkg, if (s != null) Store.rule(it.pkg).copy(s = s) else Store.rule(it.pkg).copy(blocked = true)) }
    return "“$q” → ${targets.size} apps" + (s?.let { " · ${hm(it.from)}–${hm(it.to)}" } ?: " · blocked")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Store.init(this)
        enableEdgeToEdge()
        setContent { MaterialTheme { App() } }
    }
}

@Composable fun Card2(bg: Brush? = null, content: @Composable ColumnScope.() -> Unit) {
    val m = Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(28.dp))
        .let { if (bg != null) it.background(bg) else it.background(Color.White) }.padding(18.dp)
    Column(m, content = content)
}

@Composable fun App() {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var sheet by remember { mutableStateOf<AppItem?>(null) }
    val apps = remember { loadApps(ctx) }
    val log = remember { mutableStateListOf<String>() }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose {} }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val enabled = remember(tick) { serviceOn(ctx) }

    Box(Modifier.fillMaxSize().background(BG)) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 120.dp)) {
            item { Text(listOf("App Blocker", "Apps", "AI Rules")[tab], fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(6.dp, 14.dp, 6.dp, 14.dp)) }
            when (tab) {
                0 -> {
                    if (!enabled) item {
                        Card2 {
                            Text("Turn on blocking", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("Enable AI App Blocker in Accessibility settings so it can detect opened apps.", color = TX2, modifier = Modifier.padding(vertical = 8.dp))
                            Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Open settings") }
                        }
                    }
                    item {
                        val left = (Store.focusUntil - now) / 1000
                        Card2(Brush.linearGradient(listOf(Color(0xFF10142A), Color(0xFF32267A)))) {
                            Text("Focus mode", color = Color.White.copy(.6f))
                            Text(if (left > 0) "%02d:%02d".format(left / 60, left % 60) else "Ready to focus?", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                            Text("${apps.count { Store.rule(it.pkg).blocked }} apps always blocked", color = Color.White.copy(.6f), modifier = Modifier.padding(vertical = 6.dp))
                            Button(onClick = { Store.focusUntil = if (left > 0) 0L else System.currentTimeMillis() + 25 * 60_000 },
                                colors = ButtonDefaults.buttonColors(containerColor = AC), modifier = Modifier.fillMaxWidth()) {
                                Text(if (left > 0) "End focus" else "Start focus · 25:00")
                            }
                        }
                    }
                    item { Text("BLOCK TIME", color = TX2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(8.dp)) }
                    item {
                        Card2 {
                            val l = apps.filter { Store.rule(it.pkg).s.on }
                            if (l.isEmpty()) Text("No block times yet. Open an app in the Apps tab to set one.", color = TX2)
                            l.forEach { a ->
                                val s = Store.rule(a.pkg).s
                                Row(Modifier.fillMaxWidth().clickable { sheet = a }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    a.icon?.let { Image(it, null, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))) }
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(a.label, fontWeight = FontWeight.SemiBold)
                                        Text("${hm(s.from)} – ${hm(s.to)} · ${dayTxt(s.days)}", color = TX2, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        TextField(q, { q = it }, placeholder = { Text("Search apps") }, singleLine = true, shape = RoundedCornerShape(50),
                            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
                    }
                    items(apps.filter { it.label.contains(q, true) }, key = { it.pkg }) { a ->
                        val r = Store.rule(a.pkg)
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(24.dp)).background(Color.White)
                            .clickable { sheet = a }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            a.icon?.let { Image(it, null, Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))) }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(a.label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                                Text(if (r.s.on) "⏱ ${hm(r.s.from)} – ${hm(r.s.to)} · ${dayTxt(r.s.days)}" else "+ Set block time",
                                    color = if (r.s.on) AC else TX2, fontSize = 12.sp)
                            }
                            Switch(r.blocked, { Store.set(a.pkg, r.copy(blocked = it)) })
                        }
                    }
                }
                else -> {
                    item {
                        Card2 {
                            Text("✦ Ask AI", color = AC2, fontWeight = FontWeight.Bold)
                            TextField(prompt, { prompt = it }, placeholder = { Text("e.g. block social media at night") }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                colors = TextFieldDefaults.colors(focusedContainerColor = BG, unfocusedContainerColor = BG, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
                            Button(onClick = { if (prompt.isNotBlank()) { log.add(0, aiApply(ctx, apps, prompt)); prompt = "" } }, modifier = Modifier.fillMaxWidth()) { Text("Create rule") }
                            Text("Try: “block games on weekdays”, “no video at night”, “block social while I study”.", color = TX2, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                        }
                    }
                    items(log) { Card2 { Text(it) } }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp).clip(RoundedCornerShape(50))
            .background(Color.White.copy(.85f)).padding(4.dp)) {
            listOf("Home", "Apps", "AI").forEachIndexed { i, t ->
                Box(Modifier.width(88.dp).height(46.dp).clip(RoundedCornerShape(50)).let { if (i == tab) it.background(AC.copy(.12f)) else it }
                    .clickable { tab = i }, contentAlignment = Alignment.Center) {
                    Text(t, color = if (i == tab) AC else TX2, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    sheet?.let { a -> BlockSheet(a, apps) { sheet = null } }
}

@Composable fun TimeBtn(label: String, v: Int, mod: Modifier, onSet: (Int) -> Unit) {
    val c = LocalContext.current
    Column(mod.clip(RoundedCornerShape(22.dp)).background(BG).clickable { TimePickerDialog(c, { _, h, m -> onSet(h * 60 + m) }, v / 60, v % 60, true).show() }.padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TX2, fontSize = 12.sp)
        Text(hm(v), fontSize = 28.sp, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun BlockSheet(a: AppItem, all: List<AppItem>, onClose: () -> Unit) {
    val r = Store.rule(a.pkg); val s = r.s
    fun upd(n: Sched) = Store.set(a.pkg, r.copy(s = n))
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color.White) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                a.icon?.let { Image(it, null, Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))) }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(a.label, fontSize = 20.sp, fontWeight = FontWeight.Bold); Text("Block time", color = TX2)
                }
                Switch(s.on, { upd(s.copy(on = it)) })
            }
            Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Night" to (1320 to 420), "Work" to (540 to 1020), "School" to (480 to 900)).forEach { (n, t) ->
                    Text(n, Modifier.clip(RoundedCornerShape(50)).background(BG).clickable { upd(s.copy(on = true, from = t.first, to = t.second)) }.padding(16.dp, 8.dp), fontWeight = FontWeight.SemiBold)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeBtn("Start", s.from, Modifier.weight(1f)) { upd(s.copy(on = true, from = it)) }
                TimeBtn("End", s.to, Modifier.weight(1f)) { upd(s.copy(on = true, to = it)) }
            }
            Text("REPEAT", color = TX2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                "MTWTFSS".forEachIndexed { i, ch ->
                    val on = ((s.days shr i) and 1) == 1
                    Box(Modifier.size(40.dp).clip(CircleShape).let { if (on) it.background(GRAD) else it.background(BG) }
                        .clickable { upd(s.copy(days = s.days xor (1 shl i))) }, contentAlignment = Alignment.Center) {
                        Text(ch.toString(), color = if (on) Color.White else TX2, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Button(onClick = { all.forEach { Store.set(it.pkg, Store.rule(it.pkg).copy(s = s)); }; onClose() },
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) { Text("Apply to all apps") }
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Done") }
        }
    }
}
