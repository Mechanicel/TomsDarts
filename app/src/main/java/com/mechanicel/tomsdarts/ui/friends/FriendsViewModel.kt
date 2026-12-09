package com.mechanicel.tomsdarts.ui.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mechanicel.tomsdarts.TomsDartsApp
import com.mechanicel.tomsdarts.data.repository.PlayerRepository
import com.mechanicel.tomsdarts.online.AccountRepository
import com.mechanicel.tomsdarts.online.FriendsOverview
import com.mechanicel.tomsdarts.online.FriendsRepository
import com.mechanicel.tomsdarts.online.OnlineError
import com.mechanicel.tomsdarts.online.OnlineException
import com.mechanicel.tomsdarts.online.SendRequestResult
import com.mechanicel.tomsdarts.online.cloudDisplayName
import com.mechanicel.tomsdarts.online.resolveDisplayName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel des Freunde-Bildschirms (ADR-0045): eigener Freundescode, Anfrage
 * per Code senden, Anfragen annehmen/ablehnen/zurueckziehen, Freund entfernen.
 *
 * Nur angemeldet erreichbar; ohne lokales Konto wird Firebase nicht angefasst.
 * Waehrend einer Aktion ([FriendsUiState.Content.busy]) werden weitere ignoriert.
 *
 * Das ViewModel lebt Activity-weit (Screen-Wechsel ohne Navigation), daher laedt
 * es nicht im `init`, sondern bei jedem Betreten ueber [onScreenEntered] - sonst
 * blieben z.B. „kein Profil" oder ein Fehler bis zum Prozessneustart stehen.
 */
class FriendsViewModel(
    private val accountRepository: AccountRepository,
    private val playerRepository: PlayerRepository,
    private val friendsRepository: FriendsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<FriendsUiState>(FriendsUiState.Loading)

    /** Aktueller UI-Zustand. */
    val uiState: StateFlow<FriendsUiState> = _uiState.asStateFlow()

    private val _message = MutableStateFlow<FriendsMessage?>(null)

    /** Noch nicht angezeigte Meldung (Snackbar) oder `null`. */
    val message: StateFlow<FriendsMessage?> = _message.asStateFlow()

    private val _codeInput = MutableStateFlow("")

    /** Eingabe im Feld „Freundescode". */
    val codeInput: StateFlow<String> = _codeInput.asStateFlow()

    /** UID des angemeldeten Kontos nach erfolgreichem Laden. */
    private var uid: String? = null

    private var loadJob: Job? = null

    /**
     * Beim Betreten des Screens aufrufen: laedt neu (Profil-, Login- oder
     * Teilen-Aenderungen seit dem letzten Besuch). Ein geladener Stand bleibt
     * dabei stehen, sonst wird „Laden" gezeigt.
     */
    fun onScreenEntered() = refresh()

    /** Laedt den Stand neu (auch „Erneut versuchen"). */
    fun refresh() {
        val current = _uiState.value
        if (current is FriendsUiState.Content && current.busy) return
        _uiState.value = if (current is FriendsUiState.Content) {
            current.copy(busy = true)
        } else {
            FriendsUiState.Loading
        }
        // Ein noch laufendes Laden (z.B. Rotation waehrend des ersten Ladens) ersetzen.
        loadJob?.cancel()
        loadJob = viewModelScope.launch { load() }
    }

    /** Aktualisiert die Code-Eingabe. */
    fun onCodeInputChange(value: String) {
        _codeInput.value = value
    }

    /** Sendet eine Anfrage an den Inhaber des eingegebenen Codes. */
    fun sendRequest() {
        val code = _codeInput.value
        runAction { me ->
            val message = when (friendsRepository.sendRequest(me, code)) {
                SendRequestResult.SENT -> FriendsMessage.REQUEST_SENT
                SendRequestResult.ACCEPTED_INCOMING -> FriendsMessage.NOW_FRIENDS
                SendRequestResult.INVALID_CODE -> FriendsMessage.INVALID_CODE
                SendRequestResult.UNKNOWN_CODE -> FriendsMessage.UNKNOWN_CODE
                SendRequestResult.OWN_CODE -> FriendsMessage.OWN_CODE
                SendRequestResult.ALREADY_FRIENDS -> FriendsMessage.ALREADY_FRIENDS
                SendRequestResult.ALREADY_SENT -> FriendsMessage.ALREADY_SENT
            }
            if (message == FriendsMessage.REQUEST_SENT || message == FriendsMessage.NOW_FRIENDS) {
                _codeInput.value = ""
            }
            message
        }
    }

    /** Nimmt die Anfrage von [fromUid] an. */
    fun accept(fromUid: String) = runAction { me ->
        friendsRepository.accept(me, fromUid)
        FriendsMessage.ACCEPTED
    }

    /** Lehnt die Anfrage von [fromUid] ab. */
    fun decline(fromUid: String) = runAction { me ->
        friendsRepository.decline(me, fromUid)
        FriendsMessage.DECLINED
    }

    /** Zieht die eigene Anfrage an [toUid] zurueck. */
    fun cancel(toUid: String) = runAction { me ->
        friendsRepository.cancel(me, toUid)
        FriendsMessage.CANCELLED
    }

    /** Entfernt [friendUid] als Freund (nach Bestaetigung im Screen). */
    fun remove(friendUid: String) = runAction { me ->
        friendsRepository.remove(me, friendUid)
        FriendsMessage.REMOVED
    }

    /** Quittiert die angezeigte Meldung. */
    fun onMessageShown() {
        _message.value = null
    }

    private suspend fun load() {
        try {
            val account = accountRepository.account.first()
            if (account == null) {
                _uiState.value = FriendsUiState.SignedOut
                return
            }
            val players = playerRepository.observePlayers().first()
            val name = resolveDisplayName(account.linkedPlayerId, players)
                ?.let(::cloudDisplayName)
                ?.takeIf { it.isNotEmpty() }
            if (name == null) {
                _uiState.value = FriendsUiState.NeedsProfile
                return
            }
            uid = account.uid
            show(friendsRepository.loadOverview(account.uid, name))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            val offline = (error as? OnlineException)?.error == OnlineError.NETWORK
            val current = _uiState.value
            if (current is FriendsUiState.Content) {
                // Bereits geladene Daten stehen lassen, nur melden.
                _uiState.value = current.copy(busy = false)
                _message.value = if (offline) FriendsMessage.NETWORK_ERROR else FriendsMessage.ACTION_FAILED
            } else {
                _uiState.value = FriendsUiState.Error(offline = offline)
            }
        }
    }

    private fun show(overview: FriendsOverview) {
        _uiState.value = FriendsUiState.Content(
            ownFriendCode = overview.ownFriendCode,
            friends = overview.friends,
            incoming = overview.incoming,
            outgoing = overview.outgoing,
        )
    }

    /**
     * Fuehrt eine Aktion im geladenen Zustand aus, meldet das Ergebnis und laedt
     * danach neu. Ohne geladenen Zustand bzw. waehrend [busy] passiert nichts.
     */
    private fun runAction(action: suspend (uid: String) -> FriendsMessage) {
        val current = _uiState.value as? FriendsUiState.Content ?: return
        val me = uid ?: return
        if (current.busy) return
        _uiState.value = current.copy(busy = true)
        viewModelScope.launch {
            try {
                _message.value = action(me)
                load()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _message.value = if ((error as? OnlineException)?.error == OnlineError.NETWORK) {
                    FriendsMessage.NETWORK_ERROR
                } else {
                    FriendsMessage.ACTION_FAILED
                }
            } finally {
                _uiState.update { state ->
                    if (state is FriendsUiState.Content) state.copy(busy = false) else state
                }
            }
        }
    }

    companion object {
        /** Factory mit Repositories aus dem [AppContainer] (lazy, kein Firebase beim Bauen). */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as TomsDartsApp
                FriendsViewModel(
                    accountRepository = app.container.accountRepository,
                    playerRepository = app.container.playerRepository,
                    friendsRepository = app.container.friendsRepository,
                )
            }
        }
    }
}
