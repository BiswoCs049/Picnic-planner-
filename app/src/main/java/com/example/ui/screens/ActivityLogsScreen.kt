package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.components.EmptyMeadowState
import com.example.ui.components.SearchInputBar
import com.example.ui.components.StatusPill
import com.example.ui.viewmodel.WorkspaceDataState
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ActivityLogsScreen(data: WorkspaceDataState) {
    var search by remember { mutableStateOf("") }
    var entityFilter by remember { mutableStateOf<String?>(null) }
    val entities = listOf("ADMIN", "PICNIC_PLAN", "PARTICIPANT", "PAYMENT", "EXPENSE", "SETTINGS")
    val formatter = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US) }

    val filtered = remember(data.logs, search, entityFilter) {
        data.logs.filter { log ->
            (search.isBlank() ||
                log.summary.contains(search, ignoreCase = true) ||
                log.adminUsername.contains(search, ignoreCase = true) ||
                log.actionType.contains(search, ignoreCase = true)) &&
                (entityFilter == null || log.entityType == entityFilter)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SearchInputBar(
                query = search,
                onQueryChange = { search = it },
                placeholder = "Search audit logs by admin, action, or summary...",
                testTag = "activity_search_input"
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = entityFilter == null,
                        onClick = { entityFilter = null },
                        label = { Text("All (${data.logs.size})") }
                    )
                }
                items(entities) { ent ->
                    FilterChip(
                        selected = entityFilter == ent,
                        onClick = { entityFilter = if (entityFilter == ent) null else ent },
                        label = { Text(ent.replace("_", " ")) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyMeadowState(
                    title = "No Activity Logs Yet",
                    subtitle = "All logins, participant edits, financial payments, expenses, and admin changes are recorded here."
                )
            }
        } else {
            items(filtered, key = { it.id }) { log ->
                val dateText = log.createdAt?.toDate()?.let { formatter.format(it) } ?: "Just now"
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = log.actionType.replace("_", " "),
                                bg = MaterialTheme.colorScheme.primaryContainer,
                                fg = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = dateText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(log.summary, style = MaterialTheme.typography.titleSmall)
                        if (log.details.isNotBlank()) {
                            Text(
                                text = log.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Admin: @${log.adminUsername}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
