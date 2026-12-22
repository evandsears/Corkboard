package com.corkboard.app.data.repository

import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings

object FirestoreProvider {
    // Exact named database ID configured in Corkboard V1 backend
    const val DATABASE_ID = "ai-studio-ef3bbecc-9c30-4d10-b4e2-634b0ef0b35c"

    val instance: FirebaseFirestore by lazy {
        try {
            val app = FirebaseApp.getInstance()
            FirebaseFirestore.getInstance(app).apply {
                firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        com.google.firebase.firestore.PersistentCacheSettings.newBuilder().build()
                    )
                    .build()
            }
        } catch (e: Exception) {
            FirebaseFirestore.getInstance()
        }
    }
}
