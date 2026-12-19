package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import com.example.ui.icons.filled.Schedule
import com.example.ui.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AiUiState
import com.example.engines.AiCoachRecommendationResult
import com.example.engines.AiHabitSuggestion
import com.example.engines.Engine2TrackingRepository
import com.example.ui.HabitQuestDashboardData
import com.example.ui.HabitQuestViewModel
import com.example.ui.components.pressScale
import com.example.ui.theme.BrandGreenSoft
import com.example.ui.theme.CardShape
import com.example.ui.theme.ControlShape
import kotlinx.coroutines.delay

@Composable
fun HabitCoachTabContent(
    data: HabitQuestDashboardData,
    viewModel: HabitQuestViewModel,
    aiCoachState: AiUiState<AiCoachRecommendationResult>
) {
    var selectedFocus by remember { mutableStateOf("Study & Exams") }
    var customGoal by remember { mutableStateOf("") }
    val addedTitles = remember { mutableStateListOf<String>() }
    val aiAllowed = data.privateSettings?.let {
        it.aiRecommendationsEnabled && it.aiConsentAccepted
    } == true
    var showConsentDialog by remember { mutableStateOf(false) }
    var consentShareHabits by remember(data.privateSettings?.aiShareHabits) {
        mutableStateOf(data.privateSettings?.aiShareHabits ?: false)
    }
    var consentShareStats by remember(data.privateSettings?.aiShareStats) {
        mutableStateOf(data.privateSettings?.aiShareStats ?: false)
    }
    val activeTitles = remember(data.activeHabits) {
        data.activeHabits.map { it.title.trim().lowercase() }.toSet()
    }
    var showSlowCancel by remember { mutableStateOf(false) }

    LaunchedEffect(aiCoachState) {
        if (aiCoachState is AiUiState.Loading) {
            showSlowCancel = false
            delay(6_000L)
            showSlowCancel = true
        } else {
            showSlowCancel = false
        }
    }

    val focusTopics = listOf(
        "Study & Exams",
        "Coding & Placement",
        "Fitness & Sleep",
        "Deep Focus"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "coach_generator_card") {
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(ControlShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.outline, ControlShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "Habit Coach",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (!aiAllowed) {
                            Surface(
                                shape = ControlShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = "Off",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        focusTopics.forEach { topic ->
                            FilterChip(
                                selected = selectedFocus == topic && customGoal.isBlank(),
                                onClick = {
                                    selectedFocus = topic
                                    customGoal = ""
                                },
                                shape = ControlShape,
                                label = { Text(topic, maxLines = 1) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customGoal,
                        onValueChange = { customGoal = it },
                        label = { Text("Custom goal") },
                        placeholder = { Text("e.g. DSA practice") },
                        singleLine = true,
                        shape = ControlShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_coach_custom_goal_input")
                    )

                    Surface(
                        shape = ControlShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (aiAllowed) {
                                    "Only your chosen focus prompt" +
                                        (if (data.privateSettings?.aiShareHabits == true) ", active habit titles & goals" else "") +
                                        (if (data.privateSettings?.aiShareStats == true) ", and completion rate/level" else "") +
                                        " are sent to the AI coach. Emails, college details, passwords, and tokens are never shared."
                                } else {
                                    "AI Habit Coach is off until you review and accept data sharing. No personal habit data is sent without your consent."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!aiAllowed) {
                                FilledTonalButton(
                                    onClick = { showConsentDialog = true },
                                    shape = ControlShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("ai_coach_consent_button")
                                ) {
                                    Text("Review & Enable Habit Coach", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    val generateInteraction = remember { MutableInteractionSource() }
                    Button(
                        enabled = aiAllowed && aiCoachState !is AiUiState.Loading,
                        onClick = {
                            val promptTopic = customGoal.trim().ifBlank { selectedFocus }
                            addedTitles.clear()
                            viewModel.generateAiCoachRecommendations(promptTopic)
                        },
                        interactionSource = generateInteraction,
                        shape = ControlShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .pressScale(generateInteraction)
                            .testTag("generate_ai_coach_button")
                    ) {
                        if (aiCoachState is AiUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Generating...", fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("Generate Habits", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (aiCoachState is AiUiState.Loading && showSlowCancel) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Still working on suggestions...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { viewModel.cancelAiCoachGeneration() }) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        when (aiCoachState) {
            is AiUiState.Error -> {
                item(key = "coach_error") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = CardShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = aiCoachState.message,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    val promptTopic = customGoal.trim().ifBlank { selectedFocus }
                                    addedTitles.clear()
                                    viewModel.generateAiCoachRecommendations(promptTopic)
                                }
                            ) {
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            is AiUiState.Success -> {
                item(key = "coach_summary_bubble") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = CardShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = aiCoachState.data.coachSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                items(
                    items = aiCoachState.data.suggestions,
                    key = { "ai_sug_${it.title}_${it.suggestedStartHour}" }
                ) { suggestion ->
                    val alreadyAdded = addedTitles.contains(suggestion.title) ||
                        activeTitles.contains(suggestion.title.trim().lowercase())
                    AiSuggestionHabitCard(
                        suggestion = suggestion,
                        isAdded = alreadyAdded,
                        onAdd = {
                            if (!alreadyAdded) {
                                addedTitles.add(suggestion.title)
                                viewModel.addHabitFromAiSuggestion(suggestion)
                            }
                        }
                    )
                }
            }

            else -> Unit
        }
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            title = { Text("Enable AI Habit Coach") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "When you tap Generate Habits, your focus prompt is sent to our AI service to suggest study habits. Your email, college, hostel, passwords, and login tokens are never sent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Share active habit titles & goals",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = consentShareHabits,
                            onCheckedChange = { consentShareHabits = it }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Share completion rate & level",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = consentShareStats,
                            onCheckedChange = { consentShareStats = it }
                        )
                    }
                    Text(
                        text = "You can turn this off anytime in Profile -> Reminders & Privacy.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConsentDialog = false
                        viewModel.acceptAiCoachConsent(
                            shareHabits = consentShareHabits,
                            shareStats = consentShareStats
                        )
                    },
                    modifier = Modifier.testTag("ai_consent_confirm_button")
                ) {
                    Text("I Agree")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) {
                    Text("Not Now")
                }
            }
        )
    }
}

@Composable
private fun AiSuggestionHabitCard(
    suggestion: AiHabitSuggestion,
    isAdded: Boolean,
    onAdd: () -> Unit
) {
    val startMin = suggestion.suggestedStartHour.coerceIn(5, 22) * 60
    val endMin = (startMin + suggestion.durationMinutes.coerceIn(15, 120)).coerceAtMost(1440)
    val timeWindowLabel = "${Engine2TrackingRepository.formatMinuteOfDay(startMin)} – ${Engine2TrackingRepository.formatMinuteOfDay(endMin)}"

    Surface(
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        shape = ControlShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = suggestion.category,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = timeWindowLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = suggestion.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (isAdded) {
                        Surface(
                            color = BrandGreenSoft,
                            contentColor = MaterialTheme.colorScheme.primary,
                            shape = ControlShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Added", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        val addInteraction = remember { MutableInteractionSource() }
                        FilledTonalButton(
                            onClick = onAdd,
                            interactionSource = addInteraction,
                            shape = ControlShape,
                            modifier = Modifier
                                .height(48.dp)
                                .pressScale(addInteraction)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Habit", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
