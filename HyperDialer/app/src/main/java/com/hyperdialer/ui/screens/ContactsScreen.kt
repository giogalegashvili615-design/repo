package com.hyperdialer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hyperdialer.data.ContactItem
import com.hyperdialer.ui.components.ContactAvatar
import kotlinx.coroutines.launch

@Composable
fun ContactsScreen(
    contacts: List<ContactItem>,
    onCall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (contacts.isEmpty()) {
        Column(modifier.fillMaxWidth().padding(top = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Your contacts will show up here", style = MaterialTheme.typography.titleLarge)
            Text("Allow contacts access to browse and call people.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val groups = remember(contacts) { contacts.groupBy { it.section }.toSortedMap() }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val itemIndexByLetter = remember(groups) {
        var index = 0
        buildMap {
            groups.forEach { (letter, rows) ->
                put(letter, index)
                index += 1 + rows.size
            }
        }
    }

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyColumn(
            state = state,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            groups.forEach { (letter, rows) ->
                item(key = "section-$letter") {
                    Text(letter, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 5.dp, top = 14.dp, bottom = 2.dp))
                }
                items(rows, key = { "${it.id}-${it.number}" }) { contact ->
                    Card(
                        onClick = { onCall(contact.number) },
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ContactAvatar(contact.name, contact.photoUri, size = 48.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(contact.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(contact.number, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        Column(
            Modifier.width(24.dp).fillMaxHeight().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            itemIndexByLetter.keys.forEach { letter ->
                Text(
                    letter,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        itemIndexByLetter[letter]?.let { index -> scope.launch { state.animateScrollToItem(index) } }
                    },
                )
            }
        }
    }
}
