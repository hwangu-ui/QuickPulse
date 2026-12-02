package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PollChoice
import com.example.data.PollQuestion
import com.example.data.PollResponse
import com.example.data.PollRoom
import com.example.data.QuestionStatus
import com.example.data.QuickPulseRepository
import com.example.data.RoomMember
import com.example.data.UiState
import com.example.ui.theme.LocalPollSignalColors
import kotlin.math.roundToInt

@Composable
fun ServerModeContent(
    hostedRoomsState: UiState<List<PollRoom>>,
    activeRoom: PollRoom?,
    membersState: UiState<List<RoomMember>>,
    questionsState: UiState<List<PollQuestion>>,
    inspectedQuestion: PollQuestion?,
    responsesState: UiState<List<PollResponse>>,
    isBusy: Boolean,
    onCreateGroup: (String, () -> Unit) -> Unit,
    onSelectRoom: (String) -> Unit,
    onSendQuestion: (String, String, () -> Unit) -> Unit,
    onCloseQuestion: (String, String) -> Unit,
    onDeleteQuestion: (String, String) -> Unit,
    onClearPreviousQuestions: (String) -> Unit,
    onSelectQuestion: (String) -> Unit,
    onNotifyCopied: (String) -> Unit
) {
    val context = LocalContext.current
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var inlineGroupName by rememberSaveable { mutableStateOf("") }
    var questionPrompt by rememberSaveable(activeRoom?.id) { mutableStateOf("") }
    var pendingDeleteQuestion by remember { mutableStateOf<PollQuestion?>(null) }
    var showClearPreviousDialog by rememberSaveable { mutableStateOf(false) }

    if (showCreateDialog) {
        BackHandler { showCreateDialog = false }
        CreateGroupDialog(
            isBusy = isBusy,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreateGroup(name) { showCreateDialog = false }
            }
        )
    }

    pendingDeleteQuestion?.let { questionToDelete ->
        val roomId = activeRoom?.id
        if (roomId != null) {
            BackHandler { pendingDeleteQuestion = null }
            DeleteQuestionConfirmDialog(
                questionPrompt = questionToDelete.prompt,
                isBusy = isBusy,
                onDismiss = { pendingDeleteQuestion = null },
                onConfirm = {
                    pendingDeleteQuestion = null
                    onDeleteQuestion(roomId, questionToDelete.id)
                }
            )
        }
    }

    if (showClearPreviousDialog) {
        val roomId = activeRoom?.id
        if (roomId != null) {
            BackHandler { showClearPreviousDialog = false }
            ClearPreviousQuestionsConfirmDialog(
                isBusy = isBusy,
                onDismiss = { showClearPreviousDialog = false },
                onConfirm = {
                    showClearPreviousDialog = false
                    onClearPreviousQuestions(roomId)
                }
            )
        }
    }

    when (hostedRoomsState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            ErrorStateCard(message = hostedRoomsState.message)
        }

        is UiState.Success -> {
            val rooms = hostedRoomsState.data
            if (rooms.isEmpty()) {
                CreateFirstGroupCard(
                    groupName = inlineGroupName,
                    onGroupNameChange = { inlineGroupName = it },
                    isBusy = isBusy,
                    onCreate = {
                        onCreateGroup(inlineGroupName) { inlineGroupName = "" }
                    }
                )
            } else {
                val room = activeRoom ?: rooms.first()
                val members = (membersState as? UiState.Success)?.data.orEmpty()
                val questions = (questionsState as? UiState.Success)?.data.orEmpty()
                val responses = (responsesState as? UiState.Success)?.data.orEmpty()

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    // 1. Hosted Groups Selector Strip
                    item(key = "hosted_rooms_strip") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(rooms, key = { it.id }) { item ->
                                FilterChip(
                                    selected = item.id == room.id,
                                    onClick = { onSelectRoom(item.id) },
                                    label = {
                                        Text(
                                            text = "${item.name} (${item.joinCode})",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                )
                            }
                            item(key = "new_group_chip") {
                                AssistChip(
                                    onClick = { showCreateDialog = true },
                                    label = { Text("New Group") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Create new group",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_create_group_dialog_button")
                                )
                            }
                        }
                    }

                    // 2. Room Code Hero Card
                    item(key = "room_hero_${room.id}") {
                        RoomCodeHeroCard(
                            room = room,
                            memberCount = members.size,
                            members = members,
                            onCopyCode = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Room Code", room.joinCode))
                                onNotifyCopied("Copied room code ${room.joinCode}")
                            },
                            onShareInvite = {
                                val shareText = context.getString(R.string.share_invite_template, room.name, room.joinCode)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Invite to ${room.name}"))
                            }
                        )
                    }

                    // 3. Ask Question Composer
                    item(key = "question_composer_${room.id}") {
                        QuestionComposerCard(
                            prompt = questionPrompt,
                            onPromptChange = { if (it.length <= QuickPulseRepository.MAX_PROMPT_LENGTH) questionPrompt = it },
                            isBusy = isBusy,
                            onSend = {
                                onSendQuestion(room.id, questionPrompt) {
                                    questionPrompt = ""
                                }
                            }
                        )
                    }

                    // 4. Real-Time Live Results Dashboard
                    if (inspectedQuestion != null) {
                        item(key = "live_results_${inspectedQuestion.id}") {
                            LiveResultsDashboardCard(
                                question = inspectedQuestion,
                                responses = responses,
                                connectedMembersCount = members.size,
                                isBusy = isBusy,
                                onClosePoll = { onCloseQuestion(room.id, inspectedQuestion.id) },
                                onDeleteQuestion = { pendingDeleteQuestion = inspectedQuestion }
                            )
                        }

                        if (responses.isEmpty()) {
                            item(key = "empty_responses_${inspectedQuestion.id}") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Groups,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = stringResource(R.string.no_responses_yet),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            item(key = "responses_header_${inspectedQuestion.id}") {
                                Text(
                                    text = "Individual Responses (${responses.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            items(responses, key = { it.responderId }) { response ->
                                ResponderResultRow(response = response)
                            }
                        }
                    }

                    // 5. Question History
                    if (questions.isNotEmpty()) {
                        val deletableCompletedCount = questions.count { q ->
                            QuestionStatus.fromWire(q.status) == QuestionStatus.CLOSED ||
                                q.id != room.activeQuestionId
                        }
                        item(key = "history_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Previous Questions (${questions.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (deletableCompletedCount > 0) {
                                    TextButton(
                                        onClick = { showClearPreviousDialog = true },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("clear_previous_questions_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.clear_previous_questions_cta),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }
                        }
                        items(questions, key = { it.id }) { q ->
                            val isSelected = q.id == inspectedQuestion?.id
                            val isQuestionComplete = QuestionStatus.fromWire(q.status) == QuestionStatus.CLOSED ||
                                q.id != room.activeQuestionId
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surface,
                                border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectQuestion(q.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = q.prompt,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = formatRelativeOrTime(q.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    PollStatusPill(status = QuestionStatus.fromWire(q.status))
                                    if (isQuestionComplete) {
                                        IconButton(
                                            onClick = { pendingDeleteQuestion = q },
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("delete_question_${q.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.delete_question_cta),
                                                tint = MaterialTheme.colorScheme.error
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
    }
}

@Composable
private fun CreateFirstGroupCard(
    groupName: String,
    onGroupNameChange: (String) -> Unit,
    isBusy: Boolean,
    onCreate: () -> Unit
) {
    val suggestions = listOf("Team Standup", "Friday Lunch", "Trip Vote")
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Start as Server (Host)",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Create a group to get a 6-character code. Anyone who joins can answer your questions Yes, No, or Maybe in real time.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = groupName,
                onValueChange = { if (it.length <= QuickPulseRepository.MAX_NAME_LENGTH) onGroupNameChange(it) },
                label = { Text(stringResource(R.string.create_group_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_group_name_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggestions) { preset ->
                    AssistChip(
                        onClick = { onGroupNameChange(preset) },
                        label = { Text(preset) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onCreate,
                enabled = !isBusy && groupName.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("create_group_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.create_group_cta), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun RoomCodeHeroCard(
    room: PollRoom,
    memberCount: Int,
    members: List<RoomMember>,
    onCopyCode: () -> Unit,
    onShareInvite: () -> Unit
) {
    var showMembers by rememberSaveable { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier.background(
                Brush.linearGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.82f)
                    )
                )
            )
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
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Share this code so responders can join",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.18f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showMembers = !showMembers }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = "Connected members",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$memberCount Joined",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = room.joinCode,
                            style = MaterialTheme.typography.displaySmall.copy(letterSpacing = 5.sp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag("room_join_code_text")
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = onCopyCode,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .testTag("copy_room_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.copy_code),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        IconButton(
                            onClick = onShareInvite,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .testTag("share_room_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_invite),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showMembers) {
                    Column(modifier = Modifier.padding(top = 14.dp)) {
                        Text(
                            text = if (members.isEmpty()) "No responders joined yet." else "Connected Responders:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                        )
                        if (members.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(members, key = { it.userId }) { member ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = member.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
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
}

@Composable
private fun QuestionComposerCard(
    prompt: String,
    onPromptChange: (String) -> Unit,
    isBusy: Boolean,
    onSend: () -> Unit
) {
    val quickPrompts = listOf(
        "Are you ready to start?",
        "Should we order food now?",
        "Approve this plan?"
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Broadcast a Question",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = prompt,
                onValueChange = onPromptChange,
                placeholder = { Text(stringResource(R.string.ask_question_hint)) },
                maxLines = 3,
                supportingText = {
                    Text("${prompt.length}/${QuickPulseRepository.MAX_PROMPT_LENGTH}")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("question_prompt_input")
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickPrompts) { sample ->
                    AssistChip(
                        onClick = { onPromptChange(sample) },
                        label = { Text(sample, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onSend,
                enabled = !isBusy && prompt.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("send_question_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.send_question_cta), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun LiveResultsDashboardCard(
    question: PollQuestion,
    responses: List<PollResponse>,
    connectedMembersCount: Int,
    isBusy: Boolean,
    onClosePoll: () -> Unit,
    onDeleteQuestion: () -> Unit
) {
    val signalColors = LocalPollSignalColors.current
    val status = QuestionStatus.fromWire(question.status)
    val yesCount = responses.count { it.parsedChoice() == PollChoice.YES }
    val noCount = responses.count { it.parsedChoice() == PollChoice.NO }
    val maybeCount = responses.count { it.parsedChoice() == PollChoice.MAYBE }
    val totalVotes = responses.size

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PollStatusPill(status = status)
                Text(
                    text = if (connectedMembersCount > 0) "$totalVotes / $connectedMembersCount responded" else "$totalVotes responded",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = question.prompt,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(16.dp))

            LiveBreakdownBar(
                yesCount = yesCount,
                noCount = noCount,
                maybeCount = maybeCount
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TallyStatTile(
                    label = "Yes",
                    count = yesCount,
                    total = totalVotes,
                    accent = signalColors.yesAccent,
                    container = signalColors.yesContainer,
                    icon = Icons.Rounded.CheckCircle,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tally_yes_tile")
                )
                TallyStatTile(
                    label = "No",
                    count = noCount,
                    total = totalVotes,
                    accent = signalColors.noAccent,
                    container = signalColors.noContainer,
                    icon = Icons.Rounded.Close,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tally_no_tile")
                )
                TallyStatTile(
                    label = "Maybe",
                    count = maybeCount,
                    total = totalVotes,
                    accent = signalColors.maybeAccent,
                    container = signalColors.maybeContainer,
                    icon = Icons.AutoMirrored.Rounded.Help,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tally_maybe_tile")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            if (status == QuestionStatus.OPEN) {
                OutlinedButton(
                    onClick = onClosePoll,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("close_poll_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.close_poll_cta), style = MaterialTheme.typography.labelLarge)
                }
            } else {
                OutlinedButton(
                    onClick = onDeleteQuestion,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("delete_completed_question_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.delete_question_cta), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun TallyStatTile(
    label: String,
    count: Int,
    total: Int,
    accent: Color,
    container: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    val pct = if (total > 0) ((count.toFloat() / total) * 100f).roundToInt() else 0
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$label · $pct%",
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ResponderResultRow(response: PollResponse) {
    val choice = response.parsedChoice()
    val initial = response.responderName.firstOrNull()?.uppercaseChar()?.toString() ?: "?"

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = response.responderName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatRelativeOrTime(response.updatedAt ?: response.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (choice != null) {
                ChoiceBadge(choice = choice)
            }
        }
    }
}

@Composable
private fun CreateGroupDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_group_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= QuickPulseRepository.MAX_NAME_LENGTH) name = it },
                label = { Text(stringResource(R.string.create_group_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dialog_group_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = !isBusy && name.isNotBlank(),
                modifier = Modifier.testTag("dialog_create_group_confirm")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun DeleteQuestionConfirmDialog(
    questionPrompt: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_question_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "\"$questionPrompt\"",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.delete_question_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_question_button")
            ) {
                Text(stringResource(R.string.delete_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun ClearPreviousQuestionsConfirmDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clear_previous_questions_title)) },
        text = {
            Text(
                text = stringResource(R.string.clear_previous_questions_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_clear_previous_questions_button")
            ) {
                Text(stringResource(R.string.delete_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
fun ErrorStateCard(message: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(16.dp)
        )
    }
}
