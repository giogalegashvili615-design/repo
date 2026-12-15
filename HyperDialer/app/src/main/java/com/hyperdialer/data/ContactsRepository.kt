package com.hyperdialer.data

import android.content.ContentResolver
import android.provider.ContactsContract

class ContactsRepository(private val resolver: ContentResolver) {
    fun loadContacts(): List<ContactItem> {
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
        )
        val result = mutableListOf<ContactItem>()
        val seen = HashSet<String>()
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val photoIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
            while (cursor.moveToNext()) {
                if (nameIndex < 0 || numberIndex < 0) continue
                val name = cursor.getString(nameIndex)?.trim().orEmpty()
                val number = cursor.getString(numberIndex)?.trim().orEmpty()
                if (name.isBlank() || number.isBlank()) continue
                val key = "$name|${number.filter(Char::isDigit)}"
                if (!seen.add(key)) continue
                result += ContactItem(
                    id = if (idIndex >= 0) cursor.getLong(idIndex) else 0L,
                    name = name,
                    number = number,
                    photoUri = if (photoIndex >= 0) cursor.getString(photoIndex)?.let { android.net.Uri.parse(it) } else null,
                )
            }
        }
        return result
    }
}
