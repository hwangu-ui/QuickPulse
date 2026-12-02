package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.AppMode
import com.example.data.QuickPulseRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun QuickPulseApp(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedQuickPulseScreen(user = user)
        }
    }
}

@Composable
private fun AuthenticatedQuickPulseScreen(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val displayName = remember(user.uid, user.displayName, user.email) {
        user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore('@')?.takeIf { it.isNotBlank() }
            ?: "QuickPulse User"
    }

    val repository = remember(context) {
        val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
        QuickPulseRepository(FirebaseFirestore.getInstance(databaseId))
    }

    LaunchedEffect(user.uid) {
        repository.ensureUserProfile(user)
    }

    val viewModel: QuickPulseViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                QuickPulseViewModel(
                    repository = QuickPulseRepository(db),
                    currentUserId = user.uid,
                    currentUserName = displayName
                )
            }
        }
    )

    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val hostedRoomsState by viewModel.hostedRoomsState.collectAsStateWithLifecycle()
    val activeHostedRoom by viewModel.activeHostedRoom.collectAsStateWithLifecycle()
    val roomMembersState by viewModel.roomMembersState.collectAsStateWithLifecycle()
    val roomQuestionsState by viewModel.roomQuestionsState.collectAsStateWithLifecycle()
    val inspectedQuestion by viewModel.inspectedQuestion.collectAsStateWithLifecycle()
    val questionResponsesState by viewModel.questionResponsesState.collectAsStateWithLifecycle()

    val joinedRoomsState by viewModel.joinedRoomsState.collectAsStateWithLifecycle()
    val activeJoinedSummary by viewModel.activeJoinedRoomSummary.collectAsStateWithLifecycle()
    val observedJoinedRoomState by viewModel.observedJoinedRoomState.collectAsStateWithLifecycle()
    val myResponseState by viewModel.myResponseState.collectAsStateWithLifecycle()

    BackHandler(enabled = mode == AppMode.RESPONDER) {
        viewModel.switchMode(AppMode.SERVER)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 700.dp)
                    .padding(horizontal = 16.dp)
            ) {
                // Top Brand & Account Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Signed in as $displayName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        IconButton(
                            onClick = { signOut(credentialManager, scope) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = stringResource(R.string.sign_out),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Mode Switcher Pill (Server Mode <-> Responder Mode)
                ModeSwitcherPill(
                    currentMode = mode,
                    onModeSelected = viewModel::switchMode
                )

                Spacer(modifier = Modifier.height(12.dp))

                AnimatedVisibility(visible = banner != null) {
                    banner?.let { currentBanner ->
                        ActionBannerCard(
                            banner = currentBanner,
                            onDismiss = viewModel::clearBanner,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }

                AnimatedContent(
                    targetState = mode,
                    label = "mode_transition",
                    modifier = Modifier.weight(1f)
                ) { activeMode ->
                    when (activeMode) {
                        AppMode.SERVER -> ServerModeContent(
                            hostedRoomsState = hostedRoomsState,
                            activeRoom = activeHostedRoom,
                            membersState = roomMembersState,
                            questionsState = roomQuestionsState,
                            inspectedQuestion = inspectedQuestion,
                            responsesState = questionResponsesState,
                            isBusy = isBusy,
                            onCreateGroup = { name, onDone -> viewModel.createGroup(name, onDone) },
                            onSelectRoom = viewModel::selectHostedRoom,
                            onSendQuestion = { roomId, prompt, onDone ->
                                viewModel.sendQuestion(roomId, prompt, onDone)
                            },
                            onCloseQuestion = viewModel::closeQuestion,
                            onDeleteQuestion = viewModel::deleteQuestion,
                            onClearPreviousQuestions = viewModel::clearPreviousQuestions,
                            onSelectQuestion = viewModel::selectQuestion,
                            onNotifyCopied = { msg -> viewModel.showBanner(msg) }
                        )

                        AppMode.RESPONDER -> ResponderModeContent(
                            joinedRoomsState = joinedRoomsState,
                            activeJoinedSummary = activeJoinedSummary,
                            observedRoomState = observedJoinedRoomState,
                            myResponseState = myResponseState,
                            isBusy = isBusy,
                            onJoinGroup = { code, onDone -> viewModel.joinGroup(code, onDone) },
                            onSelectJoinedRoom = viewModel::selectJoinedRoom,
                            onLeaveGroup = viewModel::leaveGroup,
                            onSubmitAnswer = viewModel::submitAnswer
                        )
                    }
                }
            }
        }
    }
}
