package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DiveDepth
import com.example.model.SubredditInfo
import com.example.model.SubscribedSubreddit

private val PRESET_TOPICS = listOf(
    "Life Hacks & Local City Tips",
    "AI & Local LLMs",
    "Hardware & Gear Reviews",
    "Home Lab & Self-Hosting",
    "Personal Finance & Investing",
    "Productivity & Workflows"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopicsSubredditsScreen(
    uiState: ResearchUiState,
    onUpdateTopic: (String) -> Unit,
    onToggleSubreddit: (String) -> Unit,
    onSelectAllSubreddits: () -> Unit,
    onClearSelectedSubreddits: () -> Unit,
    onAddSubscribedSubreddit: (String, SubredditInfo?) -> Unit,
    onRemoveSubscribedSubreddit: (String) -> Unit,
    onUpdateSubredditSearchQuery: (String) -> Unit,
    onSearchSubreddits: (String?) -> Unit,
    onUpdateKeywordDraft: (String) -> Unit,
    onAddKeyword: () -> Unit,
    onRemoveKeyword: (String) -> Unit,
    onSelectDepth: (DiveDepth) -> Unit,
    onToggleRelatedDiscovery: (Boolean) -> Unit,
    onLaunchDeepDive: () -> Unit,
    modifier: Modifier = Modifier
) {
    var manualSubInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 760.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. Topic Selection
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "1. Select Research Topic",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        OutlinedTextField(
                            value = uiState.selectedTopic,
                            onValueChange = onUpdateTopic,
                            label = { Text("Topic or Research Question") },
                            placeholder = { Text("e.g. Life hacks for San Franciscans") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topic_input")
                        )

                        if (uiState.selectedTopic.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onSearchSubreddits(uiState.selectedTopic) },
                                enabled = !uiState.isSearchingSubreddits,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("find_subs_for_topic_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Find Subreddits for \"${uiState.selectedTopic.take(26)}\"")
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PRESET_TOPICS.forEachIndexed { idx, preset ->
                                val selected = uiState.selectedTopic.equals(preset, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = { onUpdateTopic(if (selected) "" else preset) },
                                    label = { Text(preset) },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    modifier = Modifier.testTag("preset_topic_chip_$idx")
                                )
                            }
                        }
                    }
                }
            }

            // 2. Subscribed Subreddits
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "2. Subscribed Subreddits (${uiState.selectedSubreddits.size}/${uiState.subscribedSubreddits.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                TextButton(
                                    onClick = onSelectAllSubreddits,
                                    modifier = Modifier.testTag("select_all_subs_btn")
                                ) {
                                    Text("All")
                                }
                                TextButton(
                                    onClick = onClearSelectedSubreddits,
                                    modifier = Modifier.testTag("clear_subs_btn")
                                ) {
                                    Text("Clear")
                                }
                            }
                        }

                        Text(
                            text = "Tap any subscribed subreddit to include it in your targeted dive.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (uiState.subscribedSubreddits.isEmpty()) {
                            Text(
                                text = "No subscribed subreddits yet. Add one below or discover communities.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                uiState.subscribedSubreddits.forEach { sub ->
                                    val isSelected = sub.name in uiState.selectedSubreddits
                                    SubscribedSubredditChip(
                                        sub = sub,
                                        selected = isSelected,
                                        onToggle = { onToggleSubreddit(sub.name) },
                                        onRemove = { onRemoveSubscribedSubreddit(sub.name) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                        // Direct add r/subreddit
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = manualSubInput,
                                onValueChange = { manualSubInput = it },
                                label = { Text("Subscribe to r/subreddit") },
                                placeholder = { Text("e.g. mechanicalkeyboards") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (manualSubInput.isNotBlank()) {
                                            onAddSubscribedSubreddit(manualSubInput, null)
                                            manualSubInput = ""
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_subreddit_input")
                            )
                            Button(
                                onClick = {
                                    onAddSubscribedSubreddit(manualSubInput, null)
                                    manualSubInput = ""
                                },
                                enabled = manualSubInput.isNotBlank(),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("add_subreddit_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Subscribe to subreddit",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add")
                            }
                        }

                        // Live Reddit Subreddit Discovery
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = uiState.subredditSearchQuery,
                                onValueChange = onUpdateSubredditSearchQuery,
                                label = { Text("Find subreddits on Reddit") },
                                placeholder = { Text("Search topic (e.g. San Francisco, Bay Area, life hacks)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearchSubreddits(null) }),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("discover_subreddit_input")
                            )
                            OutlinedButton(
                                onClick = { onSearchSubreddits(null) },
                                enabled = uiState.subredditSearchQuery.isNotBlank() && !uiState.isSearchingSubreddits,
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("discover_subreddit_btn")
                            ) {
                                if (uiState.isSearchingSubreddits) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search Reddit communities",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (uiState.subredditSearchResults.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "DISCOVERED COMMUNITIES",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                uiState.subredditSearchResults.take(5).forEach { info ->
                                    val alreadySubscribed = uiState.subscribedSubreddits.any {
                                        it.name.equals(info.name, ignoreCase = true)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "r/${info.name}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                if (info.publicDescription.isNotBlank()) {
                                                    Text(
                                                        text = info.publicDescription,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            TextButton(
                                                onClick = { onAddSubscribedSubreddit(info.name, info) },
                                                enabled = !alreadySubscribed,
                                                modifier = Modifier.testTag("subscribe_result_${info.name}")
                                            ) {
                                                Text(if (alreadySubscribed) "Subscribed" else "+ Subscribe")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Target Keywords & Dive Depth
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "3. Target Keywords & Depth",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = uiState.keywordDraft,
                                onValueChange = onUpdateKeywordDraft,
                                label = { Text("Add keywords (comma-separated)") },
                                placeholder = { Text("e.g. Bay Area pro tips, BART, hidden gems") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { onAddKeyword() }),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("keyword_input")
                            )
                            Button(
                                onClick = onAddKeyword,
                                enabled = uiState.keywordDraft.isNotBlank(),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("add_keyword_btn")
                            ) {
                                Text("Add")
                            }
                        }

                        if (uiState.targetKeywords.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                uiState.targetKeywords.forEach { kw ->
                                    InputChip(
                                        selected = true,
                                        onClick = { onRemoveKeyword(kw) },
                                        label = { Text(kw) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove keyword $kw",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("keyword_chip_$kw")
                                    )
                                }
                            }
                        }

                        Text(
                            text = "TIMEFRAME & DEPTH",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DiveDepth.entries.forEach { depth ->
                                val selected = uiState.selectedDepth == depth
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectDepth(depth) },
                                    label = { Text(depth.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    ),
                                    modifier = Modifier.testTag("depth_chip_${depth.name}")
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Also explore related subreddits & adjacent topics",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Automatically branches into nearby communities (e.g. r/bayarea, r/AskSF, r/LifeProTips).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.includeRelatedSubreddits,
                                onCheckedChange = onToggleRelatedDiscovery,
                                modifier = Modifier.testTag("include_related_subs_switch")
                            )
                        }
                    }
                }
            }
        }

        // Sticky Launch Dive Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Button(
                        onClick = onLaunchDeepDive,
                        enabled = !uiState.isBusy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("launch_targeted_dive_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val subSummary = if (uiState.selectedSubreddits.isNotEmpty()) {
                            "Across ${uiState.selectedSubreddits.size} Subreddit(s)"
                        } else {
                            "Across Reddit"
                        }
                        Text(
                            text = if (uiState.isBusy) "Research In Progress..." else "Run Deep Dive $subSummary",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubscribedSubredditChip(
    sub: SubscribedSubreddit,
    selected: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        ),
        modifier = Modifier.testTag("subscribed_chip_${sub.name}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = "r/${sub.name}",
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_sub_${sub.name}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Unsubscribe from r/${sub.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
