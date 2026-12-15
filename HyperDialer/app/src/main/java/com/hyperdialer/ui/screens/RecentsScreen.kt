package com.hyperdialer.ui.screens

import android.provider.CallLog
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhoneMissed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hyperdialer.data.CallLogItem
import com.hyperdialer.data.ContactItem
import com.hyperdialer.ui.components.ContactAvatar
import com.hyperdialer.ui.theme.MissedRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecentsScreen(
    calls: List<CallLogItem>,
    contacts: List<ContactItem>,
    onCall: (String) -> Unit,
    onInfo: (CallLogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (calls.isEmpty()) {
        Column(modifier.fillMaxWidth().padding(top = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No recent calls", style = MaterialTheme.typography.titleLarge)
            Text("Calls you make and receive will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val groups = calls.groupBy { dateHeading(it.dateMillis) }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        groups.forEach { (heading, groupedCalls) ->
            item(key = "header-$heading") {
                Text(
                    heading,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 2.dp),
                )
            }
            items(groupedCalls, key = { it.id }) { item ->
                val matchingContact = contacts.firstOrNull { digits(it.number) == digits(item.number) }
                val displayName = item.name?.takeIf(String::isNotBlank) ?: matchingContact?.name ?: item.number.ifBlank { "Unknown" }
                RecentCallRow(
                    item = item,
                    displayName = displayName,
                    contact = matchingContact,
                    onClick = { onCall(item.number) },
                    onInfo = { onInfo(item) },
                )
            }
        }
    }
}

@Composable
private fun RecentCallRow(
    item: CallLogItem,
    displayName: String,
    contact: ContactItem?,
    onClick: () -> Unit,
    onInfo: () -> Unit,
) {
    val missed = item.type == CallLog.Calls.MISSED_TYPE || item.type == CallLog.Calls.REJECTED_TYPE
    val (icon, iconColor, label) = when (item.type) {
        CallLog.Calls.OUTGOING_TYPE -> Triple(Icons.Default.CallMade, MaterialTheme.colorScheme.primary, "Outgoing call")
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> Triple(Icons.Default.PhoneMissed, MissedRed, "Missed call")
        else -> Triple(Icons.Default.CallReceived, MaterialTheme.colorScheme.secondary, "Incoming call")
    }
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ContactAvatar(displayName, contact?.photoUri, size = 52.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(displayName, style = MaterialTheme.typography.titleMedium, color = if (missed) MissedRed else MaterialTheme.colorScheme.onSurface, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(icon, contentDescription = label, tint = iconColor, modifier = Modifier.padding(end = 1.dp))
                    Text(
                        item.number.ifBlank { "Private number" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    item.simLabel?.let { sim ->
                        Text(
                            sim,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    timestamp(item.dateMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(onClick = onInfo) {
                    Icon(Icons.Default.Info, contentDescription = "Call details", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

internal fun dateHeading(millis: Long): String {
    if (DateUtils.isToday(millis)) return "Today"
    if (DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS)) return "Yesterday"
    return SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(Date(millis))
}

private fun timestamp(millis: Long): String = if (DateUtils.isToday(millis)) {
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
} else {
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
}

private fun digits(number: String) = number.filter(Char::isDigit).takeLast(10)
