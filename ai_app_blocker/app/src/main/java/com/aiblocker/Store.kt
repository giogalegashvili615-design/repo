package com.aiblocker

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.Calendar

/** days: bit 0 = Monday ... bit 6 = Sunday. from/to: minutes since midnight. */
data class Sched(val on: Boolean = false, val from: Int = 1320, val to: Int = 420, val days: Int = 127)
data class Rule(val blocked: Boolean = false, val s: Sched = Sched())

object Store {
    val rules = mutableStateMapOf<String, Rule>()
    var focusUntil by mutableLongStateOf(0L)
    private val unlocked = HashMap<String, Long>()
    private var p: SharedPreferences? = null

    fun init(c: Context) {
        if (p != null) return
        p = c.applicationContext.getSharedPreferences("blocker", 0)
        runCatching {
            val o = JSONObject(p!!.getString("rules", "{}")!!)
            o.keys().forEach { k ->
                val j = o.getJSONObject(k)
                rules[k] = Rule(j.getBoolean("b"), Sched(j.getBoolean("on"), j.getInt("f"), j.getInt("t"), j.getInt("d")))
            }
        }
    }

    private fun save() {
        val o = JSONObject()
        rules.forEach { (k, r) ->
            o.put(k, JSONObject().put("b", r.blocked).put("on", r.s.on).put("f", r.s.from).put("t", r.s.to).put("d", r.s.days))
        }
        p?.edit()?.putString("rules", o.toString())?.apply()
    }

    fun rule(pkg: String) = rules[pkg] ?: Rule()
    fun set(pkg: String, r: Rule) { rules[pkg] = r; save() }
    fun unlock(pkg: String) { unlocked[pkg] = System.currentTimeMillis() + 5 * 60_000 }

    fun category(c: Context, pkg: String): Int =
        runCatching { c.packageManager.getApplicationInfo(pkg, 0).category }.getOrDefault(-1)

    fun scheduleActive(s: Sched): Boolean {
        if (!s.on || s.from == s.to) return false
        val c = Calendar.getInstance()
        val day = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        fun d(i: Int) = ((s.days shr ((i + 7) % 7)) and 1) == 1
        return if (s.from < s.to) d(day) && m >= s.from && m < s.to
        else (d(day) && m >= s.from) || (d(day - 1) && m < s.to)
    }

    fun isBlocked(c: Context, pkg: String): Boolean {
        if ((unlocked[pkg] ?: 0L) > System.currentTimeMillis()) return false
        val r = rule(pkg)
        if (r.blocked || scheduleActive(r.s)) return true
        return focusUntil > System.currentTimeMillis() && category(c, pkg) in
            setOf(ApplicationInfo.CATEGORY_SOCIAL, ApplicationInfo.CATEGORY_GAME, ApplicationInfo.CATEGORY_VIDEO)
    }
}
