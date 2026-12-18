package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth?
) {
    constructor(context: Context) : this(
        db = runCatching {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isNotEmpty()) {
                FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
            } else {
                null
            }
        }.getOrNull(),
        auth = runCatching {
            if (FirebaseApp.getApps(context.applicationContext).isNotEmpty()) Firebase.auth else null
        }.getOrNull()
    )

    private val idPattern = Regex("^[a-zA-Z0-9_\\-]+$")

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("Sign in with Google to use cloud backup.")
    }

    private fun validateId(id: String) {
        require(id.isNotBlank() && id.length <= 128 && idPattern.matches(id)) {
            "Invalid document ID format."
        }
    }

    fun observeCloudProjects(userId: String): Flow<List<CloudProject>> = flow {
        val firestore = db ?: return@flow
        val path = "users/$userId/projects"
        emitAll(
            firestore.collection("users").document(userId).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudPresets(userId: String): Flow<List<CloudPreset>> = flow {
        val firestore = db ?: return@flow
        val path = "users/$userId/presets"
        emitAll(
            firestore.collection("users").document(userId).collection("presets")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudPreset::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth?.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertUserProfile(profile: CloudUserProfile): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Cloud sync is not configured in this build."))
        var path = "users/${auth?.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            validateId(uid)
            val docRef = firestore.collection("users").document(uid)
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(profile.toUpdateMap()).await()
            } else {
                docRef.set(profile.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun syncProject(projectId: String, project: CloudProject): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Cloud sync is not configured in this build."))
        var path = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            validateId(uid)
            validateId(projectId)
            val docRef = firestore.collection("users").document(uid)
                .collection("projects").document(projectId)
            path = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(project.toUpdateMap()).await()
            } else {
                docRef.set(project.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudProject(projectId: String): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Cloud sync is not configured in this build."))
        var path = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            validateId(uid)
            validateId(projectId)
            val docRef = firestore.collection("users").document(uid)
                .collection("projects").document(projectId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncPreset(presetId: String, preset: CloudPreset): Result<Unit> {
        val firestore = db ?: return Result.failure(IllegalStateException("Cloud sync is not configured in this build."))
        var path = "users/${auth?.currentUser?.uid ?: "unauthenticated"}/presets/$presetId"
        return try {
            val uid = requireUserId()
            validateId(uid)
            validateId(presetId)
            val docRef = firestore.collection("users").document(uid)
                .collection("presets").document(presetId)
            path = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                docRef.set(preset.toCreateMap(uid)).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to preset.name.trim().ifBlank { "Preset" }.take(80),
                        "category" to preset.category,
                        "configJson" to preset.configJson.ifBlank { "{}" }.take(19_500),
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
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
}
