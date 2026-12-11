package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserStats(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Pemain",
    val highScore: Long = 0L,
    val gamesPlayed: Long = 0L,
    val totalLinesCleared: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScoreRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val score: Long = 0L,
    val linesCleared: Long = 0L,
    val maxCombo: Long = 0L,
    val blocksPlaced: Long = 0L,
    val highScoreRecord: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)
