package com.mechanicel.tomsdarts.online

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings

/**
 * Gemeinsamer, lazy Zugang zu den Firebase-Diensten (ADR-0044/0045).
 *
 * Das Erzeugen dieses Objekts initialisiert NICHTS. [FirebaseApp] wird erst
 * beim ersten Zugriff auf [auth] bzw. [firestore] aufgebaut - also erst, wenn
 * der Nutzer sich aktiv anmeldet oder bereits angemeldet ist. Alle Gateways der
 * Online-Schicht teilen sich eine Instanz, damit die Firestore-Einstellungen nur
 * einmal gesetzt werden.
 */
class LazyFirebase(context: Context) {

    private val appContext: Context = context.applicationContext

    private val app: FirebaseApp by lazy {
        FirebaseApp.getApps(appContext)
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: FirebaseApp.initializeApp(appContext)
            ?: throw OnlineException(OnlineError.NOT_CONFIGURED)
    }

    /** Firebase Auth (erst beim ersten Zugriff initialisiert). */
    val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance(app) }

    /**
     * Firestore (erst beim ersten Zugriff initialisiert). Nur Speicher-Cache:
     * keine Cloud-Daten auf der Platte, Room bleibt Source of Truth.
     */
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(app).apply {
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                .build()
        }
    }
}
