package com.hyperdialer.data

import android.content.ContentResolver
import android.provider.CallLog

class CallLogRepository(private val resolver: ContentResolver) {
    fun loadRecent(limit: Int = 250, accountLabels: Map<String, String> = emptyMap()): List<CallLogItem> {
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.DATE,
            CallLog.Calls.TYPE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID,
        )
        val items = mutableListOf<CallLogItem>()
        resolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC",
        )?.use { cursor ->
            val id = cursor.getColumnIndex(CallLog.Calls._ID)
            val number = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val name = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val date = cursor.getColumnIndex(CallLog.Calls.DATE)
            val type = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val duration = cursor.getColumnIndex(CallLog.Calls.DURATION)
            val account = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)
            while (cursor.moveToNext() && items.size < limit) {
                items += CallLogItem(
                    id = if (id >= 0) cursor.getLong(id) else items.size.toLong(),
                    number = if (number >= 0) cursor.getString(number).orEmpty() else "",
                    name = if (name >= 0) cursor.getString(name) else null,
                    dateMillis = if (date >= 0) cursor.getLong(date) else 0L,
                    type = if (type >= 0) cursor.getInt(type) else CallLog.Calls.MISSED_TYPE,
                    durationSeconds = if (duration >= 0) cursor.getLong(duration) else 0L,
                    simLabel = if (account >= 0) cursor.getString(account)?.let { accountLabels[it] ?: accountLabel(it) } else null,
                )
            }
        }
        return items
    }

    private fun accountLabel(accountId: String): String = if (accountId.isBlank()) "" else "SIM"
}
