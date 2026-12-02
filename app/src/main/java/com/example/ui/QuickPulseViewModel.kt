package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppMode
import com.example.data.JoinedRoom
import com.example.data.PollChoice
import com.example.data.PollQuestion
import com.example.data.PollResponse
import com.example.data.PollRoom
import com.example.data.QuickPulseRepository
import com.example.data.RoomMember
import com.example.data.UiState
import com.example.data.extractFirestoreErrorMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActionBanner(
    val message: String,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class QuickPulseViewModel(
    private val repository: QuickPulseRepository,
    val currentUserId: String,
    val currentUserName: String
) : ViewModel() {

    private val _mode = MutableStateFlow(AppMode.SERVER)
    val mode: StateFlow<AppMode> = _mode.asStateFlow()

    private val _selectedHostedRoomId = MutableStateFlow<String?>(null)
    private val _selectedQuestionId = MutableStateFlow<String?>(null)
    private val _selectedJoinedRoomId = MutableStateFlow<String?>(null)

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _banner = MutableStateFlow<ActionBanner?>(null)
    val banner: StateFlow<ActionBanner?> = _banner.asStateFlow()

    val hostedRoomsState: StateFlow<UiState<List<PollRoom>>> = repository
        .observeHostedRooms(currentUserId)
        .asUiState("Failed to load your hosted groups")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val joinedRoomsState: StateFlow<UiState<List<JoinedRoom>>> = repository
        .observeJoinedRooms(currentUserId)
        .asUiState("Failed to load joined groups")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val activeHostedRoom: StateFlow<PollRoom?> = combine(
        hostedRoomsState,
        _selectedHostedRoomId
    ) { state, selectedId ->
        val rooms = (state as? UiState.Success)?.data.orEmpty()
        rooms.firstOrNull { it.id == selectedId } ?: rooms.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val roomMembersState: StateFlow<UiState<List<RoomMember>>> = activeHostedRoom
        .flatMapLatest { room ->
            if (room == null) flowOf(UiState.Success(emptyList()))
            else repository.observeRoomMembers(room.id, currentUserId)
                .asUiState("Failed to observe group members")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val roomQuestionsState: StateFlow<UiState<List<PollQuestion>>> = activeHostedRoom
        .flatMapLatest { room ->
            if (room == null) flowOf(UiState.Success(emptyList()))
            else repository.observeRoomQuestions(room.id, currentUserId)
                .asUiState("Failed to observe group questions")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val inspectedQuestion: StateFlow<PollQuestion?> = combine(
        activeHostedRoom,
        roomQuestionsState,
        _selectedQuestionId
    ) { room, questionsState, chosenQuestionId ->
        val questions = (questionsState as? UiState.Success)?.data.orEmpty()
        if (chosenQuestionId != null) {
            questions.firstOrNull { it.id == chosenQuestionId }
                ?: questions.firstOrNull { it.id == room?.activeQuestionId }
                ?: questions.firstOrNull()
        } else {
            questions.firstOrNull { it.id == room?.activeQuestionId } ?: questions.firstOrNull()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val questionResponsesState: StateFlow<UiState<List<PollResponse>>> = combine(
        activeHostedRoom,
        inspectedQuestion
    ) { room, question ->
        room?.id to question?.id
    }.flatMapLatest { (roomId, questionId) ->
        if (roomId.isNullOrBlank() || questionId.isNullOrBlank()) {
            flowOf(UiState.Success(emptyList()))
        } else {
            repository.observeQuestionResponses(roomId, questionId, currentUserId)
                .asUiState("Failed to observe live responses")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val activeJoinedRoomSummary: StateFlow<JoinedRoom?> = combine(
        joinedRoomsState,
        _selectedJoinedRoomId
    ) { state, selectedId ->
        val rooms = (state as? UiState.Success)?.data.orEmpty()
        rooms.firstOrNull { it.roomId == selectedId } ?: rooms.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val observedJoinedRoomState: StateFlow<UiState<PollRoom?>> = activeJoinedRoomSummary
        .flatMapLatest { joined ->
            if (joined == null) flowOf(UiState.Success(null))
            else repository.observeRoom(joined.roomId, currentUserId)
                .asUiState("Failed to connect to group")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val myResponseState: StateFlow<UiState<PollResponse?>> = observedJoinedRoomState
        .flatMapLatest { roomState ->
            val room = (roomState as? UiState.Success)?.data
            val questionId = room?.activeQuestionId
            if (room == null || questionId.isNullOrBlank()) {
                flowOf(UiState.Success(null))
            } else {
                repository.observeMyResponse(room.id, questionId, currentUserId)
                    .asUiState("Failed to load your response")
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    fun switchMode(newMode: AppMode) {
        _mode.value = newMode
        clearBanner()
    }

    fun selectHostedRoom(roomId: String) {
        _selectedHostedRoomId.value = roomId
        _selectedQuestionId.value = null
    }

    fun selectQuestion(questionId: String) {
        _selectedQuestionId.value = questionId
    }

    fun selectJoinedRoom(roomId: String) {
        _selectedJoinedRoomId.value = roomId
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun showBanner(message: String, isError: Boolean = false) {
        _banner.value = ActionBanner(message, isError)
    }

    fun createGroup(name: String, onCreated: () -> Unit = {}) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _banner.value = ActionBanner("Enter a group name to continue.", isError = true)
            return
        }
        if (trimmed.length > QuickPulseRepository.MAX_NAME_LENGTH) {
            _banner.value = ActionBanner("Group name must be ${QuickPulseRepository.MAX_NAME_LENGTH} characters or less.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createRoom(trimmed, currentUserName)
            _isBusy.value = false
            result.fold(
                onSuccess = { code ->
                    _selectedHostedRoomId.value = code
                    _selectedQuestionId.value = null
                    _banner.value = ActionBanner("Group created! Share code $code with your group.")
                    onCreated()
                },
                onFailure = { error ->
                    _banner.value = ActionBanner(
                        extractFirestoreErrorMessage(error, "Could not create group."),
                        isError = true
                    )
                }
            )
        }
    }

    fun sendQuestion(roomId: String, prompt: String, onSent: () -> Unit = {}) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) {
            _banner.value = ActionBanner("Type a question to send to the group.", isError = true)
            return
        }
        if (trimmed.length > QuickPulseRepository.MAX_PROMPT_LENGTH) {
            _banner.value = ActionBanner("Question must be ${QuickPulseRepository.MAX_PROMPT_LENGTH} characters or less.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.askQuestion(roomId, trimmed)
            _isBusy.value = false
            result.fold(
                onSuccess = { questionId ->
                    _selectedQuestionId.value = questionId
                    _banner.value = ActionBanner("Question broadcast live to your group.")
                    onSent()
                },
                onFailure = { error ->
                    _banner.value = ActionBanner(
                        extractFirestoreErrorMessage(error, "Failed to send question."),
                        isError = true
                    )
                }
            )
        }
    }

    fun closeQuestion(roomId: String, questionId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.closeQuestion(roomId, questionId)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _banner.value = ActionBanner("Poll closed. Final results locked.")
                },
                onFailure = { error ->
                    _banner.value = ActionBanner(
                        extractFirestoreErrorMessage(error, "Failed to close poll."),
                        isError = true
                    )
                }
            )
        }
    }

    fun deleteQuestion(roomId: String, questionId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteQuestion(roomId, questionId)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    if (_selectedQuestionId.value == questionId) {
                        _selectedQuestionId.value = null
                    }
                    _banner.value = ActionBanner("Question deleted.")
                },
                onFailure = { error ->
                    _banner.value = ActionBanner(
                        extractFirestoreErrorMessage(error, "Failed to delete question."),
                        isError = true
                    )
                }
            )
        }
    }

    fun clearPreviousQuestions(roomId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteClosedQuestions(roomId)
            _isBusy.value = false
            result.fold(
                onSuccess = { count ->
                    _selectedQuestionId.value = null
                    val msg = if (count == 1) "Deleted 1 completed question." else "Deleted $count completed questions."
                    _banner.value = ActionBanner(msg)
                },
                onFailure = { error ->
                    _banner.value = ActionBanner(
                        extractFirestoreErrorMessage(error, "Failed to delete previous questions."),
                        isError = true
                    )
                }
            )
        }
    }

    fun joinGroup(code: String, onJoined: () -> Unit = {}) {
        val normalized = code.trim().uppercase()
        if (!normalized.matches(Regex("^[A-Z0-9]{6}$"))) {
            _banner.value = ActionBanner("Enter a 6-character alphanumeric room code.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.joinRoom(normalized, currentUserName)
            _isBusy.value = false
            result.fold(
                onSuccess = { joined ->
                    _selectedJoinedRoomId.value = joined.roomId
                    _banner.value = ActionBanner("Joined \"${joined.roomName}\"!")
                    onJoined()
                },
                onFailure = { error ->
                    _banner.value = ActionBanner(
                        extractFirestoreErrorMessage(error, "Could not join group."),
                        isError = true
                    )
                }
            )
        }
    }

    fun leaveGroup(roomId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.leaveRoom(roomId)
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    if (_selectedJoinedRoomId.value == roomId) {
                        _selectedJoinedRoomId.value = null
                    }
                    _banner.value = ActionBanner("Left group $roomId.")
                },
                onFailure = { error ->
                    _banner.value = ActionBanner(
                        extractFirestoreErrorMessage(error, "Could not leave group."),
                        isError = true
                    )
                }
            )
        }
    }

    fun submitAnswer(room: PollRoom, choice: PollChoice) {
        val questionId = room.activeQuestionId
        if (questionId.isNullOrBlank()) {
            _banner.value = ActionBanner("No active question right now.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.submitResponse(
                roomId = room.id,
                questionId = questionId,
                hostId = room.hostId,
                responderName = currentUserName,
                choice = choice
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _banner.value = ActionBanner("Sent \"${choice.label}\" to ${room.hostName}.")
                },
                onFailure = { error ->
                    _banner.value = ActionBanner(
                        extractFirestoreErrorMessage(error, "Failed to submit answer."),
                        isError = true
                    )
                }
            )
        }
    }

    private fun <T> Flow<T>.asUiState(fallbackError: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: rootError.message ?: fallbackError))
            }

    private companion object {
        const val TAG = "QuickPulseVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
