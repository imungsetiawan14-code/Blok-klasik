package com.example.data

import android.content.Context
import com.example.R
import com.example.game.BlockGameEngine
import com.example.game.SavedGameSnapshot
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ScoreRepository(
    private val db: FirebaseFirestore,
    private val localPrefs: LocalPreferencesDataSource,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localPrefs = LocalPreferencesDataSource(context.applicationContext)
    )

    val soundEnabledFlow: Flow<Boolean> = localPrefs.soundEnabledFlow

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun sanitizeDisplayName(rawName: String?): String {
        val trimmed = rawName?.trim().orEmpty()
        return if (trimmed.isEmpty()) "Pemain" else trimmed.take(60)
    }

    fun observeUserStats(userId: String): Flow<UserStats?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserStats::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTopScores(userId: String): Flow<List<ScoreRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId/scores"
        emitAll(
            db.collection("users").document(userId).collection("scores")
                .orderBy("score", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScoreRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCachedHighScore(userId: String): Flow<Int> = localPrefs.highScoreFlow(userId)

    suspend fun getCachedHighScore(userId: String): Int = localPrefs.getHighScore(userId)

    suspend fun cacheHighScoreIfHigher(userId: String, score: Int): Boolean =
        localPrefs.updateHighScoreIfHigher(userId, score)

    suspend fun setSoundEnabled(enabled: Boolean) =
        localPrefs.setSoundEnabled(enabled)

    suspend fun saveActiveGame(userId: String, snapshot: SavedGameSnapshot?) {
        val json = snapshot?.let { BlockGameEngine.serializeSnapshot(it) }
        localPrefs.saveActiveGameJson(userId, json)
    }

    suspend fun loadActiveGame(userId: String): SavedGameSnapshot? {
        val json = localPrefs.loadActiveGameJson(userId) ?: return null
        return BlockGameEngine.deserializeSnapshot(json)
    }

    suspend fun syncHighScoreToCloud(
        userId: String,
        displayName: String,
        score: Int
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val boundedScore = score.coerceIn(0, 100_000_000)
            localPrefs.updateHighScoreIfHigher(userId, boundedScore)

            val docRef = db.collection("users").document(userId)
            val existingSnap = docRef.get().await()
            val safeName = sanitizeDisplayName(displayName)
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "highScore" to boundedScore.toLong(),
                    "gamesPlayed" to 0L,
                    "totalLinesCleared" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val currentRemote = existingSnap.getLong("highScore") ?: 0L
                if (boundedScore > currentRemote) {
                    docRef.update(
                        mapOf(
                            "displayName" to safeName,
                            "highScore" to boundedScore.toLong(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordFinishedGame(
        userId: String,
        displayName: String,
        score: Int,
        linesCleared: Int,
        maxCombo: Int,
        blocksPlaced: Int,
        isHighScoreRecord: Boolean
    ): Result<Unit> {
        if (score <= 0) return Result.success(Unit)
        val userDocPath = "users/$userId"
        val scoreColPath = "users/$userId/scores"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val boundedScore = score.coerceIn(0, 100_000_000)
            val boundedLines = linesCleared.coerceIn(0, 1_000_000)
            val boundedCombo = maxCombo.coerceIn(0, 10_000)
            val boundedBlocks = blocksPlaced.coerceIn(0, 1_000_000)
            val safeName = sanitizeDisplayName(displayName)

            localPrefs.updateHighScoreIfHigher(userId, boundedScore)

            val userRef = db.collection("users").document(userId)
            val existingUser = userRef.get().await()
            if (!existingUser.exists()) {
                userRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "highScore" to boundedScore.toLong(),
                        "gamesPlayed" to 1L,
                        "totalLinesCleared" to boundedLines.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val prevHigh = existingUser.getLong("highScore") ?: 0L
                val nextHigh = maxOf(prevHigh, boundedScore.toLong())
                userRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "highScore" to nextHigh,
                        "gamesPlayed" to FieldValue.increment(1L),
                        "totalLinesCleared" to FieldValue.increment(boundedLines.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val scoreRef = db.collection("users").document(userId).collection("scores").document()
            val scorePayload = mapOf(
                "userId" to uid,
                "score" to boundedScore.toLong(),
                "linesCleared" to boundedLines.toLong(),
                "maxCombo" to boundedCombo.toLong(),
                "blocksPlaced" to boundedBlocks.toLong(),
                "highScoreRecord" to isHighScoreRecord,
                "createdAt" to FieldValue.serverTimestamp()
            )
            scoreRef.set(scorePayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$userDocPath | $scoreColPath")
            Result.failure(e)
        }
    }

    suspend fun clearAllScoreHistory(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId/scores"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }

            val scoresSnap = db.collection("users").document(userId).collection("scores").get().await()
            if (!scoresSnap.isEmpty) {
                val batch = db.batch()
                scoresSnap.documents.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }

            val userRef = db.collection("users").document(userId)
            val userSnap = userRef.get().await()
            if (userSnap.exists()) {
                userRef.update(
                    mapOf(
                        "displayName" to sanitizeDisplayName(displayName),
                        "highScore" to 0L,
                        "gamesPlayed" to 0L,
                        "totalLinesCleared" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            localPrefs.setHighScore(userId, 0)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
