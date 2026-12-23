package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Keep
@IgnoreExtraProperties
data class UserAiProfile(
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val dailyRequestLimit: Int = 100,
    val requestsToday: Int = 0,
    val totalRequests: Int = 0,
    val totalEstimatedTokens: Int = 0,
    val lastQuotaDay: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class UserUsageRepository(private val context: Context) {

    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    }

    fun todayUtcDay(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date())
    }

    fun observeUserProfile(uid: String): Flow<UserAiProfile?> = callbackFlow {
        if (uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val path = "users/$uid"
        val registration = db.collection("users")
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot == null || !snapshot.exists()) {
                    trySend(null)
                } else {
                    val profile = snapshot.toObject(
                        UserAiProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    trySend(profile)
                }
            }
        awaitClose { registration.remove() }
    }.catch { error ->
        val firestoreEx = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreEx != null) {
            handleFirestoreError(firestoreEx, OperationType.GET, "users/$uid")
            emit(null)
        } else if (error is CancellationException) {
            throw error
        } else {
            handleFirestoreError(error, OperationType.GET, "users/$uid")
            emit(null)
        }
    }

    suspend fun ensureUserProfile(
        uid: String,
        displayName: String,
        email: String
    ): Result<UserAiProfile> {
        if (uid.isBlank()) return Result.failure(IllegalStateException("User not signed in."))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val today = todayUtcDay()
            if (snap.exists()) {
                val existing = snap.toObject(
                    UserAiProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserAiProfile(userId = uid, lastQuotaDay = today)

                // Roll over daily counter if UTC day advanced
                if (existing.lastQuotaDay != today) {
                    docRef.update(
                        mapOf(
                            "requestsToday" to 0,
                            "lastQuotaDay" to today,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    Result.success(existing.copy(requestsToday = 0, lastQuotaDay = today))
                } else {
                    Result.success(existing)
                }
            } else {
                val cleanName = displayName.trim().take(100)
                val cleanEmail = email.trim().take(200)
                val createPayload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to cleanEmail,
                    "dailyRequestLimit" to 100,
                    "requestsToday" to 0,
                    "totalRequests" to 0,
                    "totalEstimatedTokens" to 0,
                    "lastQuotaDay" to today,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
                Result.success(
                    UserAiProfile(
                        userId = uid,
                        displayName = cleanName,
                        email = cleanEmail,
                        dailyRequestLimit = 100,
                        requestsToday = 0,
                        totalRequests = 0,
                        totalEstimatedTokens = 0,
                        lastQuotaDay = today
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordAiRequest(
        uid: String,
        displayName: String,
        email: String,
        estimatedTokens: Int
    ): Result<Unit> {
        if (uid.isBlank()) return Result.failure(IllegalStateException("User not signed in."))
        val path = "users/$uid"
        return try {
            val profile = ensureUserProfile(uid, displayName, email).getOrThrow()
            val today = todayUtcDay()
            val nextToday = if (profile.lastQuotaDay == today) profile.requestsToday + 1 else 1
            val nextTotal = (profile.totalRequests + 1).coerceAtMost(10_000_000)
            val safeTokens = estimatedTokens.coerceIn(1, 500_000)
            val nextTokens = (profile.totalEstimatedTokens + safeTokens).coerceAtMost(1_000_000_000)

            db.collection("users").document(uid).update(
                mapOf(
                    "requestsToday" to nextToday.coerceAtMost(100_000),
                    "totalRequests" to nextTotal,
                    "totalEstimatedTokens" to nextTokens,
                    "lastQuotaDay" to today,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDailyLimit(uid: String, newLimit: Int): Result<Unit> {
        if (uid.isBlank()) return Result.failure(IllegalStateException("User not signed in."))
        val clamped = newLimit.coerceIn(1, 5000)
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "dailyRequestLimit" to clamped,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
