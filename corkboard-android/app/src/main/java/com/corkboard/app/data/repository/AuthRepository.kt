package com.corkboard.app.data.repository

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.corkboard.app.data.model.CustomMood
import com.corkboard.app.data.model.MoodUtils
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: com.google.firebase.firestore.FirebaseFirestore = FirestoreProvider.instance
) {
    // Web / Server client ID from google-services.json for Google Sign-In tokens
    val defaultWebClientId = "652061751245-eqierj45r5kagkc21ojdvos38182inv7.apps.googleusercontent.com"

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInWithGoogle(context: Context): Result<FirebaseUser> {
        return try {
            val credentialManager = CredentialManager.create(context)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(defaultWebClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val response: GetCredentialResponse = credentialManager.getCredential(
                context = context,
                request = request
            )

            val credential = response.credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken

                val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = auth.signInWithCredential(firebaseCredential).await()
                val user = authResult.user ?: throw Exception("User is null after Google sign-in")

                syncUserDocument(user)
                Result.success(user)
            } else {
                Result.failure(Exception("Unsupported credential type: ${credential::class.java.name}"))
            }
        } catch (e: GetCredentialCancellationException) {
            android.util.Log.d("CorkboardAuth", "User cancelled Google Sign-in dialog")
            Result.failure(Exception("Sign-in cancelled."))
        } catch (e: Exception) {
            android.util.Log.e("CorkboardAuth", "Google Sign-in failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun signInAnonymously(): Result<FirebaseUser> {
        return try {
            val result = auth.signInAnonymously().await()
            val user = result.user ?: throw Exception("Anonymous sign-in user is null")
            syncUserDocument(user)
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithEmail(email: String, pass: String): Result<FirebaseUser> {
        return try {
            val result = auth.signInWithEmailAndPassword(email, pass).await()
            val user = result.user ?: throw Exception("User is null")
            syncUserDocument(user)
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signUpWithEmail(email: String, pass: String, displayName: String, emoji: String): Result<FirebaseUser> {
        return try {
            val result = auth.createUserWithEmailAndPassword(email, pass).await()
            val user = result.user ?: throw Exception("User creation failed")

            val profileUpdates = UserProfileChangeRequest.Builder()
                .setDisplayName(displayName)
                .build()
            user.updateProfile(profileUpdates).await()

            // Save user document in Firestore
            val userRef = firestore.collection("users").document(user.uid)
            val userData = mapOf(
                "uid" to user.uid,
                "email" to (user.email ?: email),
                "displayName" to displayName,
                "photoURL" to emoji,
                "createdAt" to FieldValue.serverTimestamp()
            )
            userRef.set(userData).await()

            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun syncUserDocument(user: FirebaseUser) {
        val userRef = firestore.collection("users").document(user.uid)
        val snapshot = userRef.get().await()
        if (!snapshot.exists()) {
            val userData = mutableMapOf<String, Any>(
                "uid" to user.uid,
                "email" to (user.email ?: ""),
                "createdAt" to FieldValue.serverTimestamp()
            )
            user.displayName?.let { userData["displayName"] = it }
            user.photoUrl?.toString()?.let { userData["photoURL"] = it }
            userRef.set(userData).await()
        }
    }

    suspend fun updateAvatar(photoUrlOrEmoji: String) {
        val user = auth.currentUser ?: return
        firestore.collection("users").document(user.uid)
            .update("photoURL", photoUrlOrEmoji)
            .await()
    }

    fun observeCustomMoods(userId: String): Flow<List<CustomMood>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val registration = firestore.collection("users").document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val rawList = (snapshot.get("customMoods") ?: snapshot.get("custom_moods")) as? List<*>
                    val parsedMoods = mutableListOf<CustomMood>()
                    var hasLegacyStrings = false

                    if (rawList != null) {
                        for (item in rawList) {
                            when (item) {
                                is Map<*, *> -> {
                                    @Suppress("UNCHECKED_CAST")
                                    val cm = CustomMood.fromMap(item as Map<String, Any?>)
                                    if (cm.id.isNotBlank() || cm.label.isNotBlank()) {
                                        parsedMoods.add(cm)
                                    }
                                }
                                is String -> {
                                    if (item.isNotBlank()) {
                                        hasLegacyStrings = true
                                        parsedMoods.add(CustomMood.fromLegacyString(item))
                                    }
                                }
                            }
                        }
                    }

                    // Deduplicate by slug so if a mood exists both as legacy string and map, they merge
                    val distinctMoods = parsedMoods.distinctBy { MoodUtils.toSlug(it.label) }
                    trySend(distinctMoods)

                    // Auto-migrate Firestore if legacy strings were detected so they are permanently saved as proper objects
                    if (hasLegacyStrings && distinctMoods.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            try {
                                saveCustomMoods(userId, distinctMoods)
                            } catch (e: Exception) {
                                android.util.Log.e("AuthRepository", "Failed to auto-migrate legacy custom moods: ${e.message}")
                            }
                        }
                    }
                } else {
                    trySend(emptyList())
                }
            }
        awaitClose { registration.remove() }
    }

    suspend fun saveCustomMoods(userId: String, customMoods: List<CustomMood>) {
        if (userId.isBlank()) return
        val userRef = firestore.collection("users").document(userId)
        val maps = customMoods.distinctBy { MoodUtils.toSlug(it.label) }.map { it.toMap() }
        userRef.set(
            mapOf("customMoods" to maps),
            SetOptions.merge()
        ).await()
    }

    suspend fun addCustomMood(userId: String, customMood: CustomMood) {
        val userRef = firestore.collection("users").document(userId)
        val snapshot = userRef.get().await()
        val rawList = (snapshot.get("customMoods") ?: snapshot.get("custom_moods")) as? List<*>
        val currentMoods = mutableListOf<CustomMood>()
        if (rawList != null) {
            for (item in rawList) {
                when (item) {
                    is Map<*, *> -> {
                        @Suppress("UNCHECKED_CAST")
                        currentMoods.add(CustomMood.fromMap(item as Map<String, Any?>))
                    }
                    is String -> {
                        if (item.isNotBlank()) currentMoods.add(CustomMood.fromLegacyString(item))
                    }
                }
            }
        }
        val updated = (currentMoods.filter { !it.matches(customMood.id) && !it.label.equals(customMood.label, ignoreCase = true) } + customMood)
            .distinctBy { MoodUtils.toSlug(it.label) }
        saveCustomMoods(userId, updated)
    }

    suspend fun deleteCustomMood(userId: String, customMood: CustomMood) {
        val userRef = firestore.collection("users").document(userId)
        val snapshot = userRef.get().await()
        val rawList = (snapshot.get("customMoods") ?: snapshot.get("custom_moods")) as? List<*>
        val remaining = mutableListOf<CustomMood>()
        if (rawList != null) {
            for (item in rawList) {
                val cm = when (item) {
                    is Map<*, *> -> {
                        @Suppress("UNCHECKED_CAST")
                        CustomMood.fromMap(item as Map<String, Any?>)
                    }
                    is String -> {
                        if (item.isNotBlank()) CustomMood.fromLegacyString(item) else null
                    }
                    else -> null
                }
                if (cm != null && !cm.matches(customMood.id) && !cm.label.equals(customMood.label, ignoreCase = true)) {
                    remaining.add(cm)
                }
            }
        }
        saveCustomMoods(userId, remaining.distinctBy { MoodUtils.toSlug(it.label) })
    }

    fun signOut() {
        auth.signOut()
    }

    suspend fun deleteUserAccount(): Result<Unit> {
        return try {
            val user = auth.currentUser ?: return Result.failure(Exception("No user logged in"))
            // Delete user document in Firestore
            firestore.collection("users").document(user.uid).delete().await()
            // Delete user in Firebase Auth
            user.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
