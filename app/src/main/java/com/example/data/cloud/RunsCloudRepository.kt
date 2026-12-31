package com.example.data.cloud

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val accountEmail: String = "",
    val displayName: String = "",
    val mascotName: String = "Winners",
    val dailyFocusGoalMinutes: Int = 60,
    val mcpBridgeId: String = "",
    val mcpAgentLink: String = "",
    val sleepStartHour: Int = 23,
    val sleepEndHour: Int = 7,
    val sleepModeEnabled: Boolean = false,
    val strictProtectionLocked: Boolean = true,
    val themeMode: String = "SYSTEM",
    val protectionPreset: String = "EQUILIBRADO",
    val mascotEmotion: String = "FELIZ",
    val mascotVisualStyle: String = "AIMO_FLAT",
    val showArmsAndLegs: Boolean = false,
    val selectedFocusTags: List<String> = emptyList(),
    val visualScanIntervalSeconds: Int = 7,
    val pinterestLinkBlockEnabled: Boolean = true,
    val settingsSelfProtectEnabled: Boolean = true,
    val proactiveMascotEnabled: Boolean = true,
    val overlayAutoHideEnabled: Boolean = true,
    val overlayAutoHideSeconds: Int = 8,
    val notificationsEnabled: Boolean = true,
    val autoStartOnBoot: Boolean = true,
    val restoreOverlayOnBoot: Boolean = true,
    val bootNotifyEnabled: Boolean = true,
    val termsAcceptedVersion: String = "",
    val termsAcceptedAt: Timestamp? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GoalDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val frequency: String = "diaria",
    val completed: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HabitDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val cadence: String = "diario",
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastCompletedEpochDay: Long = -1L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RestrictionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val kind: String = "domain",
    val target: String = "",
    val category: String = "personalizado",
    val source: String = "usuario",
    val enabled: Boolean = true,
    val dailyLimitMinutes: Int = 0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScheduleDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val startHour: Int = 23,
    val startMinute: Int = 0,
    val endHour: Int = 7,
    val endMinute: Int = 0,
    val mode: String = "sono",
    val enabled: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class McpBridgeMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sender: String = "system",
    val content: String = "",
    val sourceAgent: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class McpCoachCommandDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actionType: String = "",
    val actionTitle: String = "",
    val payloadJson: String = "{}",
    val status: String = "PENDENTE",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HabitCheckinDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val habitTitle: String = "",
    val epochDay: Long = 0L,
    val streakAtCheckin: Int = 1,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FocusSessionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val durationMinutes: Int = 25,
    val completedAtEpochMs: Long = 0L,
    val dayEpoch: Long = 0L,
    val source: String = "app",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}

class RunsCloudRepository(
    context: Context,
    private val auth: FirebaseAuth
) : CloudSyncGateway {
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.getString(R.string.firestore_database_id)
    )

    override fun isAuthenticated(): Boolean = auth.currentUser != null

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Usuário não autenticado.")

    private fun userDocRef(uid: String) = firestore.collection("users").document(uid)

    override fun observeProfile(): Flow<CloudStreamState<UserProfileDoc?>> {
        val uid = auth.currentUser?.uid ?: return flowOf(CloudStreamState.Success(null))
        val path = "users/$uid"
        return userDocRef(uid)
            .snapshots(MetadataChanges.EXCLUDE)
            .map<DocumentSnapshot, CloudStreamState<UserProfileDoc?>> { snap ->
                val obj = if (snap.exists()) {
                    snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
                CloudStreamState.Success(obj)
            }
            .catch { error ->
                val firestoreErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreErr == null) throw error
                val msg = FirestoreErrorHandler.handleFirestoreError(
                    firestoreErr ?: Exception(error),
                    OperationType.GET,
                    path
                )
                emit(CloudStreamState.Error(msg))
            }
    }

    override fun observeGoals(): Flow<CloudStreamState<List<GoalDoc>>> =
        observeUserSubcollection("goals", GoalDoc::class.java)

    override fun observeHabits(): Flow<CloudStreamState<List<HabitDoc>>> =
        observeUserSubcollection("habits", HabitDoc::class.java)

    override fun observeRestrictions(): Flow<CloudStreamState<List<RestrictionDoc>>> =
        observeUserSubcollection("restrictions", RestrictionDoc::class.java)

    override fun observeSchedules(): Flow<CloudStreamState<List<ScheduleDoc>>> =
        observeUserSubcollection("schedules", ScheduleDoc::class.java)

    override fun observeFocusSessions(): Flow<CloudStreamState<List<FocusSessionDoc>>> {
        val uid = auth.currentUser?.uid ?: return flowOf(CloudStreamState.Success(emptyList()))
        val path = "users/$uid/focus_sessions"
        return userDocRef(uid).collection("focus_sessions")
            .orderBy("completedAtEpochMs", Query.Direction.DESCENDING)
            .limit(120)
            .snapshots(MetadataChanges.EXCLUDE)
            .map<_, CloudStreamState<List<FocusSessionDoc>>> { snap ->
                val items = snap.documents.mapNotNull { doc ->
                    doc.toObject(FocusSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                CloudStreamState.Success(items)
            }
            .catch { error ->
                val firestoreErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreErr == null) throw error
                val msg = FirestoreErrorHandler.handleFirestoreError(
                    firestoreErr ?: Exception(error),
                    OperationType.LIST,
                    path
                )
                emit(CloudStreamState.Error(msg))
            }
    }

    fun observeMcpMessages(): Flow<CloudStreamState<List<McpBridgeMessageDoc>>> {
        val uid = auth.currentUser?.uid ?: return flowOf(CloudStreamState.Success(emptyList()))
        val path = "users/$uid/mcp_messages"
        return userDocRef(uid).collection("mcp_messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(60)
            .snapshots(MetadataChanges.EXCLUDE)
            .map<_, CloudStreamState<List<McpBridgeMessageDoc>>> { snap ->
                val items = snap.documents.mapNotNull { doc ->
                    doc.toObject(McpBridgeMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                CloudStreamState.Success(items)
            }
            .catch { error ->
                val firestoreErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreErr == null) throw error
                val msg = FirestoreErrorHandler.handleFirestoreError(
                    firestoreErr ?: Exception(error),
                    OperationType.LIST,
                    path
                )
                emit(CloudStreamState.Error(msg))
            }
    }

    fun observePendingCoachCommands(): Flow<CloudStreamState<List<McpCoachCommandDoc>>> {
        val uid = auth.currentUser?.uid ?: return flowOf(CloudStreamState.Success(emptyList()))
        val path = "users/$uid/coach_commands"
        return userDocRef(uid).collection("coach_commands")
            .whereEqualTo("status", "PENDENTE")
            .snapshots(MetadataChanges.EXCLUDE)
            .map<_, CloudStreamState<List<McpCoachCommandDoc>>> { snap ->
                val items = snap.documents.mapNotNull { doc ->
                    doc.toObject(McpCoachCommandDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                CloudStreamState.Success(items)
            }
            .catch { error ->
                val firestoreErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreErr == null) throw error
                val msg = FirestoreErrorHandler.handleFirestoreError(
                    firestoreErr ?: Exception(error),
                    OperationType.LIST,
                    path
                )
                emit(CloudStreamState.Error(msg))
            }
    }

    private fun <T : Any> observeUserSubcollection(
        subcollection: String,
        clazz: Class<T>
    ): Flow<CloudStreamState<List<T>>> {
        val uid = auth.currentUser?.uid ?: return flowOf(CloudStreamState.Success(emptyList()))
        val path = "users/$uid/$subcollection"
        return userDocRef(uid).collection(subcollection)
            .snapshots(MetadataChanges.EXCLUDE)
            .map<_, CloudStreamState<List<T>>> { snap ->
                val items = snap.documents.mapNotNull { doc ->
                    doc.toObject(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                CloudStreamState.Success(items)
            }
            .catch { error ->
                val firestoreErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreErr == null) throw error
                val msg = FirestoreErrorHandler.handleFirestoreError(
                    firestoreErr ?: Exception(error),
                    OperationType.LIST,
                    path
                )
                emit(CloudStreamState.Error(msg))
            }
    }

    suspend fun getProfileSnapshot(): Result<UserProfileDoc?> {
        return try {
            val uid = requireUserId()
            val snap = userDocRef(uid).get().await()
            val doc = if (snap.exists()) {
                snap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, "users")
            Result.failure(e)
        }
    }

    override suspend fun upsertUserProfile(
        displayName: String,
        mascotName: String,
        dailyFocusGoalMinutes: Int,
        mcpBridgeId: String,
        mcpAgentLink: String,
        sleepStartHour: Int,
        sleepEndHour: Int,
        sleepModeEnabled: Boolean,
        strictProtectionLocked: Boolean,
        extras: AccountPreferencesPayload
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = userDocRef(uid)
            val safeBridgeId = mcpBridgeId.trim().ifBlank { defaultBridgeId(uid) }.take(64)
            val safeDisplay = displayName.trim().take(80)
            val safeMascot = mascotName.trim().ifBlank { "Winners" }.take(40)
            val safeGoalMin = dailyFocusGoalMinutes.coerceIn(15, 240)
            val safeLink = mcpAgentLink.trim().take(240)
            val safeStart = sleepStartHour.coerceIn(0, 23)
            val safeEnd = sleepEndHour.coerceIn(0, 23)
            val safeEmail = extras.accountEmail.ifBlank { auth.currentUser?.email.orEmpty() }.trim().take(160)
            val safeTheme = when (extras.themeMode.uppercase()) {
                "LIGHT", "DARK", "SYSTEM" -> extras.themeMode.uppercase()
                else -> "SYSTEM"
            }
            val safePreset = when (extras.protectionPreset.uppercase()) {
                "LEVE", "EQUILIBRADO", "BLINDADO" -> extras.protectionPreset.uppercase()
                else -> "EQUILIBRADO"
            }
            val safeEmotion = extras.mascotEmotion.trim().ifBlank { "FELIZ" }.take(40)
            val safeStyle = extras.mascotVisualStyle.trim().ifBlank { "AIMO_FLAT" }.take(40)
            val safeTags = extras.selectedFocusTags.map { it.trim().take(32) }.filter { it.isNotBlank() }.take(12)
            val safeScanInterval = extras.visualScanIntervalSeconds.coerceIn(5, 20)
            val safeAutoHideSec = extras.overlayAutoHideSeconds.coerceIn(4, 30)
            val safeTermsVer = extras.termsAcceptedVersion.trim().take(24)

            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "accountEmail" to safeEmail,
                    "displayName" to safeDisplay,
                    "mascotName" to safeMascot,
                    "dailyFocusGoalMinutes" to safeGoalMin,
                    "mcpBridgeId" to safeBridgeId,
                    "mcpAgentLink" to safeLink,
                    "sleepStartHour" to safeStart,
                    "sleepEndHour" to safeEnd,
                    "sleepModeEnabled" to sleepModeEnabled,
                    "strictProtectionLocked" to strictProtectionLocked,
                    "themeMode" to safeTheme,
                    "protectionPreset" to safePreset,
                    "mascotEmotion" to safeEmotion,
                    "mascotVisualStyle" to safeStyle,
                    "showArmsAndLegs" to extras.showArmsAndLegs,
                    "selectedFocusTags" to safeTags,
                    "visualScanIntervalSeconds" to safeScanInterval,
                    "pinterestLinkBlockEnabled" to extras.pinterestLinkBlockEnabled,
                    "settingsSelfProtectEnabled" to extras.settingsSelfProtectEnabled,
                    "proactiveMascotEnabled" to extras.proactiveMascotEnabled,
                    "overlayAutoHideEnabled" to extras.overlayAutoHideEnabled,
                    "overlayAutoHideSeconds" to safeAutoHideSec,
                    "notificationsEnabled" to extras.notificationsEnabled,
                    "autoStartOnBoot" to extras.autoStartOnBoot,
                    "restoreOverlayOnBoot" to extras.restoreOverlayOnBoot,
                    "bootNotifyEnabled" to extras.bootNotifyEnabled,
                    "termsAcceptedVersion" to safeTermsVer,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (extras.markTermsAcceptedNow || safeTermsVer.isNotBlank()) {
                    payload["termsAcceptedAt"] = FieldValue.serverTimestamp()
                }
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "accountEmail" to safeEmail,
                    "displayName" to safeDisplay,
                    "mascotName" to safeMascot,
                    "dailyFocusGoalMinutes" to safeGoalMin,
                    "mcpBridgeId" to safeBridgeId,
                    "mcpAgentLink" to safeLink,
                    "sleepStartHour" to safeStart,
                    "sleepEndHour" to safeEnd,
                    "sleepModeEnabled" to sleepModeEnabled,
                    "strictProtectionLocked" to strictProtectionLocked,
                    "themeMode" to safeTheme,
                    "protectionPreset" to safePreset,
                    "mascotEmotion" to safeEmotion,
                    "mascotVisualStyle" to safeStyle,
                    "showArmsAndLegs" to extras.showArmsAndLegs,
                    "selectedFocusTags" to safeTags,
                    "visualScanIntervalSeconds" to safeScanInterval,
                    "pinterestLinkBlockEnabled" to extras.pinterestLinkBlockEnabled,
                    "settingsSelfProtectEnabled" to extras.settingsSelfProtectEnabled,
                    "proactiveMascotEnabled" to extras.proactiveMascotEnabled,
                    "overlayAutoHideEnabled" to extras.overlayAutoHideEnabled,
                    "overlayAutoHideSeconds" to safeAutoHideSec,
                    "notificationsEnabled" to extras.notificationsEnabled,
                    "autoStartOnBoot" to extras.autoStartOnBoot,
                    "restoreOverlayOnBoot" to extras.restoreOverlayOnBoot,
                    "bootNotifyEnabled" to extras.bootNotifyEnabled,
                    "termsAcceptedVersion" to safeTermsVer,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (extras.markTermsAcceptedNow) {
                    updatePayload["termsAcceptedAt"] = FieldValue.serverTimestamp()
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertGoal(
        title: String,
        description: String,
        frequency: String,
        completed: Boolean
    ): Result<Unit> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isEmpty()) return Result.success(Unit)
        val docId = stableDocId("goal", "${frequency}_$cleanTitle")
        var path = "goals/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/goals/$docId"
            val docRef = userDocRef(uid).collection("goals").document(docId)
            val safeFreq = if (frequency == "semanal") "semanal" else "diaria"
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "description" to description.trim().take(240),
                        "frequency" to safeFreq,
                        "completed" to completed,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "description" to description.trim().take(240),
                        "frequency" to safeFreq,
                        "completed" to completed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteGoal(title: String, frequency: String): Result<Unit> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isEmpty()) return Result.success(Unit)
        val docId = stableDocId("goal", "${frequency}_$cleanTitle")
        var path = "goals/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/goals/$docId"
            userDocRef(uid).collection("goals").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertHabit(
        title: String,
        cadence: String,
        currentStreak: Int,
        bestStreak: Int,
        lastCompletedEpochDay: Long?
    ): Result<Unit> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isEmpty()) return Result.success(Unit)
        val docId = stableDocId("habit", cleanTitle)
        var path = "habits/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/habits/$docId"
            val docRef = userDocRef(uid).collection("habits").document(docId)
            val safeCadence = if (cadence == "semanal") "semanal" else "diario"
            val safeEpoch = (lastCompletedEpochDay ?: -1L).coerceAtLeast(-1L)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "cadence" to safeCadence,
                        "currentStreak" to currentStreak.coerceIn(0, 100000),
                        "bestStreak" to bestStreak.coerceIn(0, 100000),
                        "lastCompletedEpochDay" to safeEpoch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to cleanTitle,
                        "cadence" to safeCadence,
                        "currentStreak" to currentStreak.coerceIn(0, 100000),
                        "bestStreak" to bestStreak.coerceIn(0, 100000),
                        "lastCompletedEpochDay" to safeEpoch,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteHabit(title: String): Result<Unit> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isEmpty()) return Result.success(Unit)
        val docId = stableDocId("habit", cleanTitle)
        var path = "habits/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/habits/$docId"
            userDocRef(uid).collection("habits").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordHabitCheckin(
        habitTitle: String,
        epochDay: Long,
        streakAtCheckin: Int
    ): Result<Unit> {
        val cleanTitle = habitTitle.trim().take(120)
        if (cleanTitle.isEmpty() || epochDay < 0L) return Result.success(Unit)
        val docId = stableDocId("hc_${epochDay}", cleanTitle)
        var path = "habit_checkins/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/habit_checkins/$docId"
            val docRef = userDocRef(uid).collection("habit_checkins").document(docId)
            val safeStreak = streakAtCheckin.coerceIn(1, 100000)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "habitTitle" to cleanTitle,
                        "epochDay" to epochDay,
                        "streakAtCheckin" to safeStreak,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "habitTitle" to cleanTitle,
                        "epochDay" to epochDay,
                        "streakAtCheckin" to safeStreak,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteHabitCheckin(habitTitle: String, epochDay: Long): Result<Unit> {
        val cleanTitle = habitTitle.trim().take(120)
        if (cleanTitle.isEmpty() || epochDay < 0L) return Result.success(Unit)
        val docId = stableDocId("hc_${epochDay}", cleanTitle)
        var path = "habit_checkins/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/habit_checkins/$docId"
            userDocRef(uid).collection("habit_checkins").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordFocusSession(
        label: String,
        durationMinutes: Int,
        completedAtEpochMs: Long,
        dayEpoch: Long,
        source: String
    ): Result<Unit> {
        val cleanLabel = label.trim().ifBlank { "Foco profundo" }.take(100)
        val safeDur = durationMinutes.coerceIn(1, 360)
        val safeSource = if (source == "coach") "coach" else "app"
        val docId = stableDocId("fs", "${completedAtEpochMs}_${safeDur}_$cleanLabel")
        var path = "focus_sessions/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/focus_sessions/$docId"
            val docRef = userDocRef(uid).collection("focus_sessions").document(docId)
            if (!docRef.get().await().exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "label" to cleanLabel,
                        "durationMinutes" to safeDur,
                        "completedAtEpochMs" to completedAtEpochMs.coerceAtLeast(1L),
                        "dayEpoch" to dayEpoch.coerceAtLeast(0L),
                        "source" to safeSource,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Lista de restrições é estritamente append-only (sem operação delete, proibida em firestore.rules).
     */
    override suspend fun upsertRestriction(
        kind: String,
        target: String,
        category: String,
        source: String,
        enabled: Boolean,
        dailyLimitMinutes: Int
    ): Result<Unit> {
        val safeKind = when (kind) {
            "domain", "keyword", "app_limit" -> kind
            else -> return Result.failure(IllegalArgumentException("Tipo de restrição inválido: $kind"))
        }
        val cleanTarget = target.trim().take(180)
        if (cleanTarget.isEmpty()) return Result.success(Unit)
        val docId = stableDocId("res_${safeKind}", cleanTarget)
        var path = "restrictions/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/restrictions/$docId"
            val docRef = userDocRef(uid).collection("restrictions").document(docId)
            val safeCategory = category.trim().ifBlank { "personalizado" }.take(40)
            val safeSource = source.trim().ifBlank { "usuario" }.take(30)
            val safeLimit = dailyLimitMinutes.coerceIn(0, 1440)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "kind" to safeKind,
                        "target" to cleanTarget,
                        "category" to safeCategory,
                        "source" to safeSource,
                        "enabled" to enabled,
                        "dailyLimitMinutes" to safeLimit,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "category" to safeCategory,
                        "enabled" to enabled,
                        "dailyLimitMinutes" to safeLimit,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertSchedule(
        title: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        mode: String,
        enabled: Boolean
    ): Result<Unit> {
        val cleanTitle = title.trim().take(100)
        if (cleanTitle.isEmpty()) return Result.success(Unit)
        val safeMode = if (mode == "sono") "sono" else "foco"
        val docId = stableDocId("sch_${safeMode}", cleanTitle)
        var path = "schedules/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/schedules/$docId"
            val docRef = userDocRef(uid).collection("schedules").document(docId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "startHour" to startHour.coerceIn(0, 23),
                        "startMinute" to startMinute.coerceIn(0, 59),
                        "endHour" to endHour.coerceIn(0, 23),
                        "endMinute" to endMinute.coerceIn(0, 59),
                        "mode" to safeMode,
                        "enabled" to enabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "startHour" to startHour.coerceIn(0, 23),
                        "startMinute" to startMinute.coerceIn(0, 59),
                        "endHour" to endHour.coerceIn(0, 23),
                        "endMinute" to endMinute.coerceIn(0, 59),
                        "mode" to safeMode,
                        "enabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteSchedule(title: String, mode: String): Result<Unit> {
        val cleanTitle = title.trim().take(100)
        if (cleanTitle.isEmpty()) return Result.success(Unit)
        val safeMode = if (mode == "sono") "sono" else "foco"
        val docId = stableDocId("sch_${safeMode}", cleanTitle)
        var path = "schedules/$docId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/schedules/$docId"
            userDocRef(uid).collection("schedules").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun addMcpMessage(
        sender: String,
        content: String,
        sourceAgent: String
    ): Result<Unit> {
        val cleanContent = content.trim().take(2000)
        if (cleanContent.isEmpty()) return Result.success(Unit)
        val normalizedSender = when (sender.lowercase()) {
            "user" -> "user"
            "coach" -> "coach"
            else -> "system"
        }
        var path = "mcp_messages"
        return try {
            val uid = requireUserId()
            val col = userDocRef(uid).collection("mcp_messages")
            val ref = col.document()
            path = "users/$uid/mcp_messages/${ref.id}"
            ref.set(
                mapOf(
                    "userId" to uid,
                    "sender" to normalizedSender,
                    "content" to cleanContent,
                    "sourceAgent" to sourceAgent.trim().take(80),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCoachCommandStatus(commandId: String, status: String): Result<Unit> {
        val safeStatus = when (status) {
            "EXECUTADO", "RECUSADO", "PENDENTE" -> status
            else -> return Result.failure(IllegalArgumentException("Status inválido: $status"))
        }
        var path = "coach_commands/$commandId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/coach_commands/$commandId"
            userDocRef(uid).collection("coach_commands").document(commandId)
                .update(
                    mapOf(
                        "status" to safeStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun getAllUserCloudState(): Result<CloudSyncBundle> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val root = userDocRef(uid)
            val profileSnap = root.get().await()
            val goalsSnap = root.collection("goals").get().await()
            val habitsSnap = root.collection("habits").get().await()
            val restrictionsSnap = root.collection("restrictions").get().await()
            val schedulesSnap = root.collection("schedules").get().await()
            val focusSnap = root.collection("focus_sessions")
                .orderBy("completedAtEpochMs", Query.Direction.DESCENDING)
                .limit(120)
                .get()
                .await()

            val bundle = CloudSyncBundle(
                profile = if (profileSnap.exists()) {
                    profileSnap.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null,
                goals = goalsSnap.documents.mapNotNull {
                    it.toObject(GoalDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                },
                habits = habitsSnap.documents.mapNotNull {
                    it.toObject(HabitDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                },
                restrictions = restrictionsSnap.documents.mapNotNull {
                    it.toObject(RestrictionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                },
                schedules = schedulesSnap.documents.mapNotNull {
                    it.toObject(ScheduleDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                },
                focusSessions = focusSnap.documents.mapNotNull {
                    it.toObject(FocusSessionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            )
            Result.success(bundle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    companion object {
        fun defaultBridgeId(uid: String): String {
            val clean = uid.replace(Regex("[^A-Za-z0-9]"), "").take(10).lowercase()
            return "runs-$clean"
        }

        fun stableDocId(prefix: String, key: String): String {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest(key.lowercase().trim().toByteArray(Charsets.UTF_8))
            val hex = bytes.take(12).joinToString("") { "%02x".format(it) }
            return "${prefix}_$hex"
        }
    }
}

data class CloudSyncBundle(
    val profile: UserProfileDoc?,
    val goals: List<GoalDoc>,
    val habits: List<HabitDoc>,
    val restrictions: List<RestrictionDoc>,
    val schedules: List<ScheduleDoc>,
    val focusSessions: List<FocusSessionDoc> = emptyList()
)
