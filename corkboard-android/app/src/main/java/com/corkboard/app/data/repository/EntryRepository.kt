package com.corkboard.app.data.repository

import com.corkboard.app.data.model.Entry
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

class EntryRepository(
    private val firestore: com.google.firebase.firestore.FirebaseFirestore = FirestoreProvider.instance
) {
    private companion object {
        const val MAX_BATCH_SIZE = 450
    }

    fun observeEntries(userId: String): Flow<List<Entry>> = callbackFlow {
        if (userId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val registration = firestore.collection("users")
            .document(userId)
            .collection("entries")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val entries = snapshot.documents.mapNotNull { doc ->
                        val entry = doc.toObject(Entry::class.java) ?: return@mapNotNull null
                        if (entry.id.isEmpty()) entry.copy(id = doc.id) else entry
                    }
                    trySend(entries)
                }
            }

        awaitClose { registration.remove() }
    }

    suspend fun hasAnyEntries(userId: String): Boolean {
        val snapshot = firestore.collection("users")
            .document(userId)
            .collection("entries")
            .limit(1)
            .get()
            .await()
        return !snapshot.isEmpty
    }

    suspend fun addEntriesBatch(userId: String, entries: List<Entry>) {
        if (entries.isEmpty()) return
        val entriesCollection = firestore.collection("users")
            .document(userId)
            .collection("entries")

        for (chunk in entries.chunked(MAX_BATCH_SIZE)) {
            val batch = firestore.batch()
            for (post in chunk) {
                val entryData = mutableMapOf<String, Any>(
                    "createdAt" to (post.createdAt ?: FieldValue.serverTimestamp()),
                    "uid" to userId,
                    "favorite" to (post.favorite == true)
                )
                post.content?.takeIf { it.isNotBlank() }?.let { entryData["content"] = it.trim() }
                post.mood?.takeIf { it.isNotBlank() }?.let { entryData["mood"] = it }
                post.image?.takeIf { it.isNotBlank() }?.let { entryData["image"] = it }
                batch.set(entriesCollection.document(), entryData)
            }
            batch.commit().await()
        }
    }

    suspend fun addEntry(
        userId: String,
        content: String?,
        mood: String?,
        image: String?
    ): String {
        val entryData = mutableMapOf<String, Any>(
            "createdAt" to FieldValue.serverTimestamp(),
            "uid" to userId,
            "favorite" to false
        )
        content?.takeIf { it.isNotBlank() }?.let { entryData["content"] = it.trim() }
        mood?.takeIf { it.isNotBlank() }?.let { entryData["mood"] = it }
        image?.takeIf { it.isNotBlank() }?.let { entryData["image"] = it }

        val docRef = firestore.collection("users")
            .document(userId)
            .collection("entries")
            .add(entryData)
            .await()
        return docRef.id
    }

    suspend fun updateEntry(
        userId: String,
        entryId: String,
        content: String?,
        mood: String?,
        image: String?,
        favorite: Boolean? = null
    ) {
        val updates = mutableMapOf<String, Any>(
            "content" to (content?.takeIf { it.isNotBlank() }?.trim() ?: FieldValue.delete()),
            "mood" to (mood?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
            "image" to (image?.takeIf { it.isNotBlank() } ?: FieldValue.delete())
        )
        if (favorite != null) {
            updates["favorite"] = favorite
        }

        firestore.collection("users")
            .document(userId)
            .collection("entries")
            .document(entryId)
            .update(updates)
            .await()
    }

    suspend fun toggleFavorite(userId: String, entryId: String, currentFavorite: Boolean) {
        firestore.collection("users")
            .document(userId)
            .collection("entries")
            .document(entryId)
            .update("favorite", !currentFavorite)
            .await()
    }

    suspend fun deleteEntry(userId: String, entryId: String) {
        firestore.collection("users")
            .document(userId)
            .collection("entries")
            .document(entryId)
            .delete()
            .await()
    }

    suspend fun deleteAllEntries(userId: String) {
        val entriesRef = firestore.collection("users")
            .document(userId)
            .collection("entries")
        val snapshot = entriesRef.get().await()

        for (chunk in snapshot.documents.chunked(MAX_BATCH_SIZE)) {
            val batch = firestore.batch()
            for (doc in chunk) {
                batch.delete(doc.reference)
            }
            batch.commit().await()
        }
    }

    suspend fun exportEntriesToJson(userId: String): String {
        val snapshot = firestore.collection("users")
            .document(userId)
            .collection("entries")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .get()
            .await()

        return withContext(Dispatchers.Default) {
            val jsonArray = JSONArray()
            for (doc in snapshot.documents) {
                val entry = doc.toObject(Entry::class.java)?.let {
                    if (it.id.isEmpty()) it.copy(id = doc.id) else it
                }
                if (entry != null) {
                    val obj = JSONObject().apply {
                        put("id", entry.id)
                        put("uid", entry.uid)
                        entry.content?.let { put("content", it) }
                        entry.mood?.let { put("mood", it) }
                        entry.image?.let { put("image", it) }
                        put("favorite", entry.favorite ?: false)
                        entry.createdAt?.let { put("createdAtMs", it.toDate().time) }
                    }
                    jsonArray.put(obj)
                }
            }
            jsonArray.toString(2)
        }
    }

    suspend fun importEntriesFromJson(userId: String, jsonString: String): Int {
        val parsedItems = withContext(Dispatchers.Default) {
            val jsonArray = JSONArray(jsonString)
            List(jsonArray.length()) { i ->
                val obj = jsonArray.getJSONObject(i)
                val entryData = mutableMapOf<String, Any>(
                    "uid" to userId,
                    "favorite" to obj.optBoolean("favorite", false)
                )
                if (obj.has("content")) entryData["content"] = obj.getString("content")
                if (obj.has("mood")) entryData["mood"] = obj.getString("mood")
                if (obj.has("image")) entryData["image"] = obj.getString("image")

                if (obj.has("createdAtMs")) {
                    val ms = obj.getLong("createdAtMs")
                    entryData["createdAt"] = Timestamp(Date(ms))
                } else {
                    entryData["createdAt"] = FieldValue.serverTimestamp()
                }
                entryData
            }
        }

        val entriesCollection = firestore.collection("users")
            .document(userId)
            .collection("entries")

        for (chunk in parsedItems.chunked(MAX_BATCH_SIZE)) {
            val batch = firestore.batch()
            for (entryData in chunk) {
                batch.set(entriesCollection.document(), entryData)
            }
            batch.commit().await()
        }
        return parsedItems.size
    }
}
