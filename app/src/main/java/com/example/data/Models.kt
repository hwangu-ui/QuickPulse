package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppMode {
    SERVER,
    RESPONDER
}

enum class PollChoice(val wireValue: String, val label: String) {
    YES("yes", "Yes"),
    NO("no", "No"),
    MAYBE("maybe", "Maybe");

    companion object {
        fun fromWire(raw: String?): PollChoice? =
            entries.firstOrNull { it.wireValue == raw }
    }
}

enum class QuestionStatus(val wireValue: String) {
    OPEN("open"),
    CLOSED("closed");

    companion object {
        fun fromWire(raw: String?): QuestionStatus =
            entries.firstOrNull { it.wireValue == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class JoinedRoom(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val roomName: String = "",
    val hostId: String = "",
    val hostName: String = "",
    @ServerTimestamp val joinedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PollRoom(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val name: String = "",
    val joinCode: String = "",
    val activeQuestionId: String? = null,
    val activeQuestionPrompt: String? = null,
    val activeQuestionStatus: String? = null,
    @ServerTimestamp val activeQuestionCreatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomMember(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val hostId: String = "",
    val userId: String = "",
    val displayName: String = "",
    @ServerTimestamp val joinedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PollQuestion(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val hostId: String = "",
    val prompt: String = "",
    val status: String = QuestionStatus.OPEN.wireValue,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PollResponse(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val questionId: String = "",
    val hostId: String = "",
    val responderId: String = "",
    val responderName: String = "",
    val choice: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedChoice(): PollChoice? = PollChoice.fromWire(choice)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
