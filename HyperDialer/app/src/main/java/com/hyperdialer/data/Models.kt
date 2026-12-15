package com.hyperdialer.data

import android.net.Uri

data class ContactItem(
    val id: Long,
    val name: String,
    val number: String,
    val photoUri: Uri?,
) {
    val section: String
        get() = name.firstOrNull()?.uppercaseChar()?.takeIf(Char::isLetter)?.toString() ?: "#"
}

data class CallLogItem(
    val id: Long,
    val number: String,
    val name: String?,
    val dateMillis: Long,
    val type: Int,
    val durationSeconds: Long,
    val simLabel: String?,
)

data class PhoneAccountOption(
    val id: String,
    val label: String,
    val handle: android.telecom.PhoneAccountHandle,
)
