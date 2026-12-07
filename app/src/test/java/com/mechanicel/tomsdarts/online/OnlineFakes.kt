package com.mechanicel.tomsdarts.online

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.mechanicel.tomsdarts.data.dao.PlayerDao
import com.mechanicel.tomsdarts.data.entity.Player
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Test-Fakes der Online-Schicht (ADR-0044): kein echtes Firebase, kein
 * Credential Manager, kein Dateisystem.
 */

/** In-Memory-DataStore; [failWrites]/[failReads] simulieren IO-Fehler. */
class InMemoryPreferencesDataStore : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    var failWrites = false
    var failReads = false

    override val data: Flow<Preferences> = state.map {
        if (failReads) throw IOException("Lesen fehlgeschlagen")
        it
    }

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        if (failWrites) throw IOException("Speicher voll")
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}

/** Fake-[AuthGateway], der alle Aufrufe protokolliert ([calls]). */
class FakeAuthGateway : AuthGateway {
    val calls = mutableListOf<String>()
    var user: AccountUser? = null
    var signInResult: AccountUser = AccountUser(uid = "uid-1", email = "tom@example.com")
    var failure: OnlineException? = null

    /** Nur die Re-Authentifizierung schlaegt fehl (Rest laeuft normal). */
    var reauthFailure: OnlineException? = null

    override fun currentUser(): AccountUser? {
        calls += "currentUser"
        return user
    }

    override suspend fun signInWithGoogle(idToken: String): AccountUser {
        calls += "signIn:$idToken"
        failure?.let { throw it }
        user = signInResult
        return signInResult
    }

    override suspend fun signOut() {
        calls += "signOut"
        failure?.let { throw it }
        user = null
    }

    override suspend fun reauthenticate(freshIdToken: String) {
        calls += "reauth:$freshIdToken"
        reauthFailure?.let { throw it }
        failure?.let { throw it }
    }

    override suspend fun deleteCurrentUser() {
        calls += "delete"
        failure?.let { throw it }
        user = null
    }
}

/** Fake-[GoogleIdTokenSource] mit festem [result]. */
class FakeTokenSource(
    var result: GoogleIdTokenResult = GoogleIdTokenResult.Success("token"),
) : GoogleIdTokenSource {
    var requests = 0
    var clears = 0

    override suspend fun requestIdToken(activityContext: Context): GoogleIdTokenResult {
        requests++
        return result
    }

    override suspend fun clearCredentialState() {
        clears++
    }
}

/** Minimaler In-Memory-[PlayerDao] fuer ViewModel-Tests. */
class FakePlayerDao(initial: List<Player> = emptyList()) : PlayerDao {
    val players = MutableStateFlow(initial)

    override suspend fun insert(player: Player): Long {
        val id = (players.value.maxOfOrNull { it.id } ?: 0) + 1
        players.value = players.value + player.copy(id = id)
        return id
    }

    override suspend fun update(player: Player) {
        players.value = players.value.map { if (it.id == player.id) player else it }
    }

    override suspend fun delete(player: Player) {
        players.value = players.value.filterNot { it.id == player.id }
    }

    override suspend fun getAll(): List<Player> = players.value

    override suspend fun getById(id: Long): Player? = players.value.firstOrNull { it.id == id }

    override fun observeAll(): Flow<List<Player>> = players.map { list -> list.sortedBy { it.name } }
}
