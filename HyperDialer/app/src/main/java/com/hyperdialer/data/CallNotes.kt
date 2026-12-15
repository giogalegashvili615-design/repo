package com.hyperdialer.data

import android.content.Context

class CallNotes(context: Context) {
    private val prefs = context.getSharedPreferences("call-notes", Context.MODE_PRIVATE)

    fun read(key: String): String = prefs.getString(key, "").orEmpty()
    fun save(key: String, note: String) { prefs.edit().putString(key, note.trim()).apply() }

    companion object {
        fun keyFor(number: String): String = number.filter(Char::isDigit).ifBlank { "unknown" }
    }
}
