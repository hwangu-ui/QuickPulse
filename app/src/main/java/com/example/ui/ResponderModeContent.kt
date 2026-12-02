package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.HowToVote
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.JoinedRoom
import com.example.data.PollChoice
import com.example.data.PollResponse
import com.example.data.PollRoom
import com.example.data.QuestionStatus
import com.example.data.QuickPulseRepository
import com.example.data.UiState
import com.example.ui.theme.LocalPollSignalColors

@Composable
fun ResponderModeContent(
    joinedRoomsState: UiState<List<JoinedRoom>>,
    activeJoinedSummary: JoinedRoom?,
    observedRoomState: UiState<PollRoom?>,
    myResponseState: UiState<PollResponse?>,
    isBusy: Boolean,
    onJoinGroup: (String, () -> Unit) -> Unit,
    onSelectJoinedRoom: (String) -> Unit,
    onLeaveGroup: (String) -> Unit,
    onSubmitAnswer: (PollRoom, PollChoice) -> Unit
) {
    var codeInput by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // 1. Join Group Bar
        item(key = "join_group_card") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.join_group_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { raw ->
                                val filtered = raw.uppercase().filter { it.isLetterOrDigit() }
                                if (filtered.length <= QuickPulseRepository.ROOM_CODE_LENGTH) {
                                    codeInput = filtered
                                }
                            },
                            placeholder = { Text(stringResource(R.string.join_group_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("join_code_input")
                        )
                        Button(
                            onClick = {
                                onJoinGroup(codeInput) { codeInput = "" }
                            },
                            enabled = !isBusy && codeInput.length == QuickPulseRepository.ROOM_CODE_LENGTH,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("join_group_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.join_group_cta))
                        }
                    }
                }
            }
        }

        // 2. Joined Groups & Active Poll
        when (joinedRoomsState) {
            is UiState.Loading -> {
                item(key = "joined_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item(key = "joined_error") {
                    ErrorStateCard(message = joinedRoomsState.message)
                }
            }

            is UiState.Success -> {
                val joinedRooms = joinedRoomsState.data
                if (joinedRooms.isEmpty()) {
                    item(key = "joined_empty") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.HowToVote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No Groups Joined Yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Ask the host in Server Mode for their 6-character code, enter it above, and answer questions live with Yes, No, or Maybe.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    val activeSummary = activeJoinedSummary ?: joinedRooms.first()
                    item(key = "joined_strip") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(joinedRooms, key = { it.roomId }) { item ->
                                    FilterChip(
                                        selected = item.roomId == activeSummary.roomId,
                                        onClick = { onSelectJoinedRoom(item.roomId) },
                                        label = {
                                            Text(
                                                text = "${item.roomName} (${item.roomId})",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onLeaveGroup(activeSummary.roomId) },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("leave_group_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ExitToApp,
                                    contentDescription = stringResource(R.string.leave_group),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item(key = "active_poll_${activeSummary.roomId}") {
                        when (observedRoomState) {
                            is UiState.Loading -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }

                            is UiState.Error -> {
                                ErrorStateCard(message = observedRoomState.message)
                            }

                            is UiState.Success -> {
                                val room = observedRoomState.data
                                if (room == null) {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = "This group is no longer available.",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            TextButton(onClick = { onLeaveGroup(activeSummary.roomId) }) {
                                                Text("Remove from list")
                                            }
                                        }
                                    }
                                } else {
                                    val myResponse = (myResponseState as? UiState.Success)?.data
                                    ResponderQuestionCard(
                                        room = room,
                                        myChoice = myResponse?.parsedChoice(),
                                        isBusy = isBusy,
                                        onVote = { choice -> onSubmitAnswer(room, choice) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResponderQuestionCard(
    room: PollRoom,
    myChoice: PollChoice?,
    isBusy: Boolean,
    onVote: (PollChoice) -> Unit
) {
    val signalColors = LocalPollSignalColors.current
    val questionPrompt = room.activeQuestionPrompt
    val questionId = room.activeQuestionId

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = room.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Host: ${room.hostName} · Code ${room.joinCode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!questionId.isNullOrBlank()) {
                    PollStatusPill(status = QuestionStatus.fromWire(room.activeQuestionStatus))
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (questionId.isNullOrBlank() || questionPrompt.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.waiting_for_question),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "New questions from ${room.hostName} will appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val isOpen = QuestionStatus.fromWire(room.activeQuestionStatus) == QuestionStatus.OPEN

                Text(
                    text = questionPrompt,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("responder_question_prompt")
                )

                Spacer(modifier = Modifier.height(20.dp))

                VoteOptionButton(
                    label = stringResource(R.string.choice_yes),
                    subtitle = "Confirm / Agree",
                    icon = Icons.Rounded.CheckCircle,
                    selected = myChoice == PollChoice.YES,
                    enabled = isOpen && !isBusy,
                    accent = signalColors.yesAccent,
                    container = signalColors.yesContainer,
                    onClick = { onVote(PollChoice.YES) },
                    modifier = Modifier.testTag("vote_yes_button")
                )
                Spacer(modifier = Modifier.height(12.dp))
                VoteOptionButton(
                    label = stringResource(R.string.choice_no),
                    subtitle = "Decline / Disagree",
                    icon = Icons.Rounded.Close,
                    selected = myChoice == PollChoice.NO,
                    enabled = isOpen && !isBusy,
                    accent = signalColors.noAccent,
                    container = signalColors.noContainer,
                    onClick = { onVote(PollChoice.NO) },
                    modifier = Modifier.testTag("vote_no_button")
                )
                Spacer(modifier = Modifier.height(12.dp))
                VoteOptionButton(
                    label = stringResource(R.string.choice_maybe),
                    subtitle = "Unsure / Tentative",
                    icon = Icons.AutoMirrored.Rounded.Help,
                    selected = myChoice == PollChoice.MAYBE,
                    enabled = isOpen && !isBusy,
                    accent = signalColors.maybeAccent,
                    container = signalColors.maybeContainer,
                    onClick = { onVote(PollChoice.MAYBE) },
                    modifier = Modifier.testTag("vote_maybe_button")
                )

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when {
                            !isOpen && myChoice != null -> "Poll closed. Your final answer: ${myChoice.label}."
                            !isOpen -> "This poll has been closed by the host."
                            myChoice != null -> "Answered ${myChoice.label} · Tap another option to change while live."
                            else -> "Tap Yes, No, or Maybe to send your response live."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoteOptionButton(
    label: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    accent: Color,
    container: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> accent
            else -> container.copy(alpha = if (enabled) 0.5f else 0.25f)
        },
        label = "vote_btn_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else accent,
        label = "vote_btn_fg"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = accent.copy(alpha = if (enabled) 0.7f else 0.3f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = "SELECTED",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}
