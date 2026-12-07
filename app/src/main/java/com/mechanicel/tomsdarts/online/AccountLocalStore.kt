package com.mechanicel.tomsdarts.online

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Prozessweiter Preferences-DataStore des lokalen Konto-Zustands (ADR-0044),
 * getrennt von den App-Einstellungen (`settings`). Liegt lokal unter
 * `files/datastore/account.preferences_pb`; eine korrupte Datei gilt als
 * „nicht angemeldet".
 */
internal val Context.accountDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "account",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Lokaler Konto-Zustand nach dem Muster des `SettingsRepository` (ADR-0040/0044):
 * angemeldete Firebase-UID + E-Mail und die Verknuepfung Konto -> lokaler
 * Spieler. Dieser Zustand ist das Gate der lazy Online-Schicht: Nur wenn hier
 * ein Konto steht, wird Firebase ueberhaupt angefasst.
 *
 * Lesefehler ([IOException]) liefern „nicht angemeldet" statt eines Absturzes.
 */
class AccountLocalStore(
    private val dataStore: DataStore<Preferences>,
) {

    /** Gespeichertes Konto oder `null` (nie angemeldet bzw. abgemeldet). */
    val account: Flow<LocalAccount?> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            prefs[Keys.UID]?.let { uid ->
                LocalAccount(
                    uid = uid,
                    email = prefs[Keys.EMAIL],
                    linkedPlayerId = prefs[Keys.LINKED_PLAYER_ID],
                    shareStats = uid in prefs[Keys.SHARE_STATS_UIDS].orEmpty(),
                )
            }
        }
        .distinctUntilChanged()

    /**
     * Speichert das angemeldete Konto. Wechselt die UID (anderes Google-Konto),
     * wird eine bestehende Spieler-Verknuepfung verworfen.
     */
    suspend fun saveAccount(user: AccountUser) {
        dataStore.edit { prefs ->
            if (prefs[Keys.UID] != user.uid) prefs.remove(Keys.LINKED_PLAYER_ID)
            prefs[Keys.UID] = user.uid
            if (user.email != null) prefs[Keys.EMAIL] = user.email else prefs.remove(Keys.EMAIL)
        }
    }

    /** Verknuepft den lokalen Spieler [playerId] mit dem Konto; ohne Konto No-op. */
    suspend fun linkPlayer(playerId: Long) {
        dataStore.edit { prefs ->
            if (prefs[Keys.UID] != null) prefs[Keys.LINKED_PLAYER_ID] = playerId
        }
    }

    /**
     * Schaltet „Statistik teilen" (ADR-0046) fuer das angemeldete Konto ein bzw.
     * aus; ohne Konto No-op. Gespeichert wird je UID (Menge), damit der Schalter
     * eines anderen Kontos auf demselben Geraet erhalten bleibt.
     */
    suspend fun setShareStats(enabled: Boolean) {
        dataStore.edit { prefs ->
            val uid = prefs[Keys.UID] ?: return@edit
            val uids = prefs[Keys.SHARE_STATS_UIDS].orEmpty()
            prefs[Keys.SHARE_STATS_UIDS] = if (enabled) uids + uid else uids - uid
        }
    }

    /**
     * Entfernt Konto und Verknuepfung (Logout / Konto geloescht).
     *
     * @param keepShareStats `true` (Logout): „Statistik teilen" bleibt fuer diese
     *   UID gemerkt - der Cloud-Eintrag besteht ja weiter und nach erneutem Login
     *   mit demselben Konto stimmt der Schalter wieder (ADR-0046). `false` (Konto
     *   geloescht): nur die UID dieses Kontos wird vergessen; andere Konten behalten
     *   ihren Schalter.
     */
    suspend fun clear(keepShareStats: Boolean = false) {
        dataStore.edit { prefs ->
            val uid = prefs[Keys.UID]
            val shareUids = prefs[Keys.SHARE_STATS_UIDS].orEmpty()
                .let { if (keepShareStats || uid == null) it else it - uid }
            prefs.clear()
            if (shareUids.isNotEmpty()) prefs[Keys.SHARE_STATS_UIDS] = shareUids
        }
    }

    /** Schluessel der gespeicherten Werte - NIE umbenennen (stehen so auf den Geraeten). */
    private object Keys {
        val UID = stringPreferencesKey("account_uid")
        val EMAIL = stringPreferencesKey("account_email")
        val LINKED_PLAYER_ID = longPreferencesKey("linked_player_id")
        val SHARE_STATS_UIDS = stringSetPreferencesKey("share_stats_uids")
    }
}
