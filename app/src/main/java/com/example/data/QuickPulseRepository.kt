package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class QuickPulseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val random = SecureRandom()

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeName(raw: String?, fallback: String): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty()) fallback else trimmed.take(MAX_NAME_LENGTH)
    }

    private fun generateRoomCode(): String {
        val sb = StringBuilder(ROOM_CODE_LENGTH)
        repeat(ROOM_CODE_LENGTH) {
            sb.append(ROOM_CODE_ALPHABET[random.nextInt(ROOM_CODE_ALPHABET.length)])
        }
        return sb.toString()
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        if (uid.isBlank()) return Result.failure(IllegalStateException("Missing authenticated UID"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val safeName = sanitizeName(user.displayName ?: user.email?.substringBefore('@'), "QuickPulse User")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeHostedRooms(hostId: String): Flow<List<PollRoom>> {
        if (hostId.isBlank()) return flow { emit(emptyList()) }
        val path = "rooms"
        return db.collection("rooms")
            .whereEqualTo("hostId", hostId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PollRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfAuthenticated(error, OperationType.LIST, path, hostId)
                throw error
            }
    }

    fun observeRoom(roomId: String, expectedUid: String): Flow<PollRoom?> {
        if (roomId.isBlank() || expectedUid.isBlank()) return flow { emit(null) }
        val path = "rooms/$roomId"
        return db.collection("rooms")
            .document(roomId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(PollRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfAuthenticated(error, OperationType.GET, path, expectedUid)
                throw error
            }
    }

    fun observeRoomMembers(roomId: String, hostId: String): Flow<List<RoomMember>> {
        if (roomId.isBlank() || hostId.isBlank()) return flow { emit(emptyList()) }
        val path = "rooms/$roomId/members"
        return db.collection("rooms")
            .document(roomId)
            .collection("members")
            .whereEqualTo("hostId", hostId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RoomMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.joinedAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfAuthenticated(error, OperationType.LIST, path, hostId)
                throw error
            }
    }

    fun observeRoomQuestions(roomId: String, hostId: String): Flow<List<PollQuestion>> {
        if (roomId.isBlank() || hostId.isBlank()) return flow { emit(emptyList()) }
        val path = "rooms/$roomId/questions"
        return db.collection("rooms")
            .document(roomId)
            .collection("questions")
            .whereEqualTo("hostId", hostId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PollQuestion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfAuthenticated(error, OperationType.LIST, path, hostId)
                throw error
            }
    }

    fun observeQuestionResponses(roomId: String, questionId: String, hostId: String): Flow<List<PollResponse>> {
        if (roomId.isBlank() || questionId.isBlank() || hostId.isBlank()) return flow { emit(emptyList()) }
        val path = "rooms/$roomId/questions/$questionId/responses"
        return db.collection("rooms")
            .document(roomId)
            .collection("questions")
            .document(questionId)
            .collection("responses")
            .whereEqualTo("hostId", hostId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PollResponse::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfAuthenticated(error, OperationType.LIST, path, hostId)
                throw error
            }
    }

    fun observeJoinedRooms(userId: String): Flow<List<JoinedRoom>> {
        if (userId.isBlank()) return flow { emit(emptyList()) }
        val path = "users/$userId/joinedRooms"
        return db.collection("users")
            .document(userId)
            .collection("joinedRooms")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(JoinedRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.joinedAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                logStreamErrorIfAuthenticated(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeMyResponse(roomId: String, questionId: String, userId: String): Flow<PollResponse?> {
        if (roomId.isBlank() || questionId.isBlank() || userId.isBlank()) return flow { emit(null) }
        val path = "rooms/$roomId/questions/$questionId/responses/$userId"
        return db.collection("rooms")
            .document(roomId)
            .collection("questions")
            .document(questionId)
            .collection("responses")
            .document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(PollResponse::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfAuthenticated(error, OperationType.GET, path, userId)
                throw error
            }
    }

    suspend fun createRoom(name: String, hostName: String): Result<String> {
        var docPath = "rooms"
        return try {
            val uid = requireUserId()
            val trimmedName = name.trim()
            require(trimmedName.isNotEmpty() && trimmedName.length <= MAX_NAME_LENGTH) {
                "Group name must be 1 to $MAX_NAME_LENGTH characters."
            }
            val safeHostName = sanitizeName(hostName, "Host")

            var chosenCode: String? = null
            repeat(5) {
                val candidate = generateRoomCode()
                val snap = db.collection("rooms").document(candidate).get().await()
                if (!snap.exists()) {
                    chosenCode = candidate
                    return@repeat
                }
            }
            val roomCode = chosenCode ?: throw IllegalStateException("Could not allocate a room code. Try again.")
            val docRef = db.collection("rooms").document(roomCode)
            docPath = docRef.path

            val payload = mapOf(
                "hostId" to uid,
                "hostName" to safeHostName,
                "name" to trimmedName,
                "joinCode" to roomCode,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(roomCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun askQuestion(roomId: String, prompt: String): Result<String> {
        var docPath = "rooms/$roomId/questions"
        return try {
            val uid = requireUserId()
            require(ROOM_CODE_REGEX.matches(roomId)) { "Invalid room code." }
            val trimmedPrompt = prompt.trim()
            require(trimmedPrompt.isNotEmpty() && trimmedPrompt.length <= MAX_PROMPT_LENGTH) {
                "Question must be 1 to $MAX_PROMPT_LENGTH characters."
            }

            val roomRef = db.collection("rooms").document(roomId)
            val roomSnap = roomRef.get().await()
            val prevActiveId = roomSnap.getString("activeQuestionId")
            val prevActiveStatus = roomSnap.getString("activeQuestionStatus")
            val shouldClosePrevious = !prevActiveId.isNullOrBlank() &&
                prevActiveStatus == QuestionStatus.OPEN.wireValue &&
                roomRef.collection("questions").document(prevActiveId).get().await()
                    .let { it.exists() && it.getString("status") == QuestionStatus.OPEN.wireValue }

            val questionRef = roomRef.collection("questions").document()
            docPath = questionRef.path

            val batch = db.batch()
            if (shouldClosePrevious && prevActiveId != null) {
                batch.update(
                    roomRef.collection("questions").document(prevActiveId),
                    mapOf(
                        "status" to QuestionStatus.CLOSED.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                questionRef,
                mapOf(
                    "roomId" to roomId,
                    "hostId" to uid,
                    "prompt" to trimmedPrompt,
                    "status" to QuestionStatus.OPEN.wireValue,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                roomRef,
                mapOf(
                    "activeQuestionId" to questionRef.id,
                    "activeQuestionPrompt" to trimmedPrompt,
                    "activeQuestionStatus" to QuestionStatus.OPEN.wireValue,
                    "activeQuestionCreatedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(questionRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun closeQuestion(roomId: String, questionId: String): Result<Unit> {
        val docPath = "rooms/$roomId/questions/$questionId"
        return try {
            requireUserId()
            require(ROOM_CODE_REGEX.matches(roomId)) { "Invalid room code." }
            require(questionId.isNotBlank()) { "Question ID is required." }

            val roomRef = db.collection("rooms").document(roomId)
            val questionRef = roomRef.collection("questions").document(questionId)
            val roomSnap = roomRef.get().await()
            val isRoomActiveOpen = roomSnap.getString("activeQuestionId") == questionId &&
                roomSnap.getString("activeQuestionStatus") == QuestionStatus.OPEN.wireValue

            val batch = db.batch()
            batch.update(
                questionRef,
                mapOf(
                    "status" to QuestionStatus.CLOSED.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (isRoomActiveOpen) {
                batch.update(
                    roomRef,
                    mapOf(
                        "activeQuestionStatus" to QuestionStatus.CLOSED.wireValue,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteQuestion(roomId: String, questionId: String): Result<Unit> {
        val docPath = "rooms/$roomId/questions/$questionId"
        return try {
            val uid = requireUserId()
            require(ROOM_CODE_REGEX.matches(roomId)) { "Invalid room code." }
            require(questionId.isNotBlank()) { "Question ID is required." }

            val roomRef = db.collection("rooms").document(roomId)
            val questionRef = roomRef.collection("questions").document(questionId)

            val responsesSnap = questionRef.collection("responses")
                .whereEqualTo("hostId", uid)
                .get()
                .await()

            for (chunk in responsesSnap.documents.chunked(MAX_BATCH_DELETE)) {
                val respBatch = db.batch()
                for (doc in chunk) {
                    respBatch.delete(doc.reference)
                }
                respBatch.commit().await()
            }

            val roomSnap = roomRef.get().await()
            val isActive = roomSnap.getString("activeQuestionId") == questionId

            val finalBatch = db.batch()
            finalBatch.delete(questionRef)
            if (isActive) {
                finalBatch.update(
                    roomRef,
                    mapOf(
                        "activeQuestionId" to FieldValue.delete(),
                        "activeQuestionPrompt" to FieldValue.delete(),
                        "activeQuestionStatus" to FieldValue.delete(),
                        "activeQuestionCreatedAt" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            finalBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteClosedQuestions(roomId: String): Result<Int> {
        val docPath = "rooms/$roomId/questions"
        return try {
            val uid = requireUserId()
            require(ROOM_CODE_REGEX.matches(roomId)) { "Invalid room code." }

            val roomRef = db.collection("rooms").document(roomId)
            val roomSnap = roomRef.get().await()
            val activeQuestionId = roomSnap.getString("activeQuestionId")

            val questionsSnap = roomRef.collection("questions")
                .whereEqualTo("hostId", uid)
                .get()
                .await()

            val toDelete = questionsSnap.documents.filter { doc ->
                doc.getString("status") == QuestionStatus.CLOSED.wireValue || doc.id != activeQuestionId
            }

            if (toDelete.isEmpty()) {
                return Result.success(0)
            }

            var clearsActive = false
            for (qDoc in toDelete) {
                if (qDoc.id == activeQuestionId) clearsActive = true
                val respSnap = qDoc.reference.collection("responses")
                    .whereEqualTo("hostId", uid)
                    .get()
                    .await()
                for (chunk in respSnap.documents.chunked(MAX_BATCH_DELETE)) {
                    val respBatch = db.batch()
                    for (respDoc in chunk) {
                        respBatch.delete(respDoc.reference)
                    }
                    respBatch.commit().await()
                }
            }

            for (chunk in toDelete.chunked(MAX_BATCH_DELETE)) {
                val qBatch = db.batch()
                for (qDoc in chunk) {
                    qBatch.delete(qDoc.reference)
                }
                qBatch.commit().await()
            }

            if (clearsActive) {
                roomRef.update(
                    mapOf(
                        "activeQuestionId" to FieldValue.delete(),
                        "activeQuestionPrompt" to FieldValue.delete(),
                        "activeQuestionStatus" to FieldValue.delete(),
                        "activeQuestionCreatedAt" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(toDelete.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(joinCode: String, displayName: String): Result<JoinedRoom> {
        val code = joinCode.trim().uppercase()
        var docPath = "rooms/$code"
        return try {
            val uid = requireUserId()
            require(ROOM_CODE_REGEX.matches(code)) {
                "Enter a valid 6-character code (letters and numbers)."
            }
            val safeName = sanitizeName(displayName, "Participant")

            val roomRef = db.collection("rooms").document(code)
            val roomSnap = roomRef.get().await()
            if (!roomSnap.exists()) {
                return Result.failure(IllegalArgumentException("No group found for code \"$code\"."))
            }

            val roomName = sanitizeName(roomSnap.getString("name"), "Group $code")
            val hostId = roomSnap.getString("hostId").orEmpty()
            val hostName = sanitizeName(roomSnap.getString("hostName"), "Host")
            require(hostId.isNotBlank()) { "Group metadata is incomplete." }

            val memberRef = roomRef.collection("members").document(uid)
            val joinedRef = db.collection("users").document(uid).collection("joinedRooms").document(code)
            docPath = joinedRef.path

            val memberExists = memberRef.get().await().exists()
            val joinedExists = joinedRef.get().await().exists()

            val batch = db.batch()
            if (memberExists) {
                batch.update(
                    memberRef,
                    mapOf(
                        "displayName" to safeName,
                        "joinedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    memberRef,
                    mapOf(
                        "roomId" to code,
                        "hostId" to hostId,
                        "userId" to uid,
                        "displayName" to safeName,
                        "joinedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (joinedExists) {
                batch.update(
                    joinedRef,
                    mapOf(
                        "roomName" to roomName,
                        "hostName" to hostName,
                        "joinedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    joinedRef,
                    mapOf(
                        "userId" to uid,
                        "roomId" to code,
                        "roomName" to roomName,
                        "hostId" to hostId,
                        "hostName" to hostName,
                        "joinedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            Result.success(
                JoinedRoom(
                    id = code,
                    userId = uid,
                    roomId = code,
                    roomName = roomName,
                    hostId = hostId,
                    hostName = hostName
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomId: String): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            require(ROOM_CODE_REGEX.matches(roomId)) { "Invalid room code." }
            val joinedRef = db.collection("users").document(uid).collection("joinedRooms").document(roomId)
            val memberRef = db.collection("rooms").document(roomId).collection("members").document(uid)
            docPath = joinedRef.path

            val batch = db.batch()
            batch.delete(joinedRef)
            batch.delete(memberRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitResponse(
        roomId: String,
        questionId: String,
        hostId: String,
        responderName: String,
        choice: PollChoice
    ): Result<Unit> {
        var docPath = "rooms/$roomId/questions/$questionId/responses"
        return try {
            val uid = requireUserId()
            require(ROOM_CODE_REGEX.matches(roomId)) { "Invalid room code." }
            require(questionId.isNotBlank() && hostId.isNotBlank()) { "Missing question context." }
            val safeName = sanitizeName(responderName, "Participant")

            val responseRef = db.collection("rooms")
                .document(roomId)
                .collection("questions")
                .document(questionId)
                .collection("responses")
                .document(uid)
            docPath = responseRef.path

            val existing = responseRef.get().await().exists()
            if (existing) {
                responseRef.update(
                    mapOf(
                        "choice" to choice.wireValue,
                        "responderName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                responseRef.set(
                    mapOf(
                        "roomId" to roomId,
                        "questionId" to questionId,
                        "hostId" to hostId,
                        "responderId" to uid,
                        "responderName" to safeName,
                        "choice" to choice.wireValue,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfAuthenticated(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    companion object {
        const val ROOM_CODE_LENGTH = 6
        const val MAX_NAME_LENGTH = 80
        const val MAX_PROMPT_LENGTH = 280
        private const val MAX_BATCH_DELETE = 400
        private const val ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val ROOM_CODE_REGEX = Regex("^[A-Z0-9]{6}$")
    }
}
