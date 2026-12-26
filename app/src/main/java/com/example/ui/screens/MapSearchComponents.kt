package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.map.ParsedPlaceQuery
import com.example.data.map.PlaceSuggestion
import com.example.data.map.PredictedPlace
import com.example.data.map.SavedPlace
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.MeadowEmeraldContainer

/**
 * Smart search box featuring:
 * - Inline ghost-typing suggestion (Tab / Right Arrow on keyboard, tap chip on mobile)
 * - Natural language filter chip preview & typo-correction hint
 * - Debounced autocomplete dropdown (up to 5 results)
 * - Pre-typing predicted places (saved + recent + time of day + distance)
 */
@Composable
fun SmartPlaceSearchSection(
    query: String,
    ghostSuffix: String,
    parsedQuery: ParsedPlaceQuery?,
    isSuggesting: Boolean,
    suggestions: List<PlaceSuggestion>,
    predictions: List<PredictedPlace>,
    savedPlaces: List<SavedPlace>,
    savedNames: Set<String>,
    onQueryChange: (String) -> Unit,
    onAcceptGhost: () -> Unit,
    onSubmitSearch: () -> Unit,
    onPickSuggestion: (PlaceSuggestion) -> Unit,
    onToggleSaveSuggestion: (PlaceSuggestion) -> Unit,
    onPickPrediction: (PredictedPlace) -> Unit,
    onPickSavedPlace: (SavedPlace) -> Unit,
    onRemoveSavedPlace: (SavedPlace) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val ghostColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text("Search Odisha places (e.g. Puri, cafes within 2 km)") },
                placeholder = { Text("Try 'bhubneswar', 'chilka', 'resturant', or 'fuel along route'") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSuggesting) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(16.dp)
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.testTag("smart_search_clear")
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                visualTransformation = remember(ghostSuffix, ghostColor) {
                    androidx.compose.ui.text.input.VisualTransformation { text ->
                        if (ghostSuffix.isEmpty() || text.isEmpty()) {
                            androidx.compose.ui.text.input.TransformedText(
                                text,
                                androidx.compose.ui.text.input.OffsetMapping.Identity
                            )
                        } else {
                            val combined = androidx.compose.ui.text.buildAnnotatedString {
                                append(text)
                                pushStyle(androidx.compose.ui.text.SpanStyle(color = ghostColor))
                                append(ghostSuffix)
                                pop()
                            }
                            val origLen = text.length
                            val mapping = object : androidx.compose.ui.text.input.OffsetMapping {
                                override fun originalToTransformed(offset: Int): Int =
                                    offset.coerceIn(0, origLen)

                                override fun transformedToOriginal(offset: Int): Int =
                                    offset.coerceIn(0, origLen)
                            }
                            androidx.compose.ui.text.input.TransformedText(combined, mapping)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            ghostSuffix.isNotEmpty() &&
                            (event.key == Key.Tab || event.key == Key.DirectionRight)
                        ) {
                            onAcceptGhost()
                            true
                        } else {
                            false
                        }
                    }
                    .testTag("smart_search_input")
            )
        }

        // Mobile-friendly tap-to-accept ghost typing completion row
        if (ghostSuffix.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onAcceptGhost)
                    .testTag("ghost_typing_suggestion")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = query,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = ghostSuffix,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Tap / Tab",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Typo-correction & Natural Language query insight pills
        if (parsedQuery != null && query.isNotBlank() && (parsedQuery.wasCorrected || parsedQuery.activeFiltersSummary.isNotBlank())) {
            Surface(
                color = MeadowEmeraldContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_search_parsed_hint")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MeadowEmerald, modifier = Modifier.size(15.dp))
                    val text = buildString {
                        if (parsedQuery.wasCorrected) {
                            append("Typo fix: \"${parsedQuery.correctedQuery}\"")
                            if (parsedQuery.activeFiltersSummary.isNotBlank()) append(" • ")
                        }
                        append(parsedQuery.activeFiltersSummary)
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall,
                        color = MeadowEmerald,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                }
            }
        }

        // Autocomplete results (up to 5 suggestions)
        if (query.trim().length >= 2 && suggestions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_autocomplete_list")
            ) {
                Column {
                    suggestions.take(5).forEachIndexed { idx, suggestion ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        val shortName = suggestion.displayName.substringBefore(",").trim().ifBlank { suggestion.displayName }
                        val isSaved = shortName.lowercase() in savedNames
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onPickSuggestion(suggestion) }
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                                .testTag("autocomplete_item_$idx"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = shortName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = suggestion.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onToggleSaveSuggestion(suggestion) },
                                modifier = Modifier.testTag("autocomplete_save_$idx")
                            ) {
                                Icon(
                                    if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = if (isSaved) "Remove saved place" else "Save place",
                                    tint = if (isSaved) HarvestAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pre-typing Place Predictions (when search input is empty/short)
        if (query.trim().length < 2 && predictions.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("place_predictions_row")
            ) {
                items(predictions, key = { it.id }) { pred ->
                    AssistChip(
                        onClick = { onPickPrediction(pred) },
                        label = {
                            Text(
                                text = "${pred.title} (${pred.reason})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (pred.isSaved) Icons.Rounded.Bookmark else Icons.Rounded.History,
                                contentDescription = null,
                                tint = if (pred.isSaved) HarvestAmber else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("prediction_chip_${pred.id}")
                    )
                }
            }
        }

        // Saved Places quick strip
        if (savedPlaces.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = HarvestAmber, modifier = Modifier.size(16.dp))
                Text("Saved Places", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("saved_places_row")
            ) {
                items(savedPlaces, key = { it.id }) { saved ->
                    AssistChip(
                        onClick = { onPickSavedPlace(saved) },
                        label = { Text(saved.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = {
                            IconButton(
                                onClick = { onRemoveSavedPlace(saved) },
                                modifier = Modifier.testTag("remove_saved_${saved.id}")
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Remove ${saved.name}", modifier = Modifier.size(16.dp))
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("saved_place_chip_${saved.id}")
                    )
                }
            }
        }
    }
}
