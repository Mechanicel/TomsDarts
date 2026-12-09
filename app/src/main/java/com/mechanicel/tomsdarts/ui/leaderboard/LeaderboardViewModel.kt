package com.mechanicel.tomsdarts.ui.leaderboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mechanicel.tomsdarts.TomsDartsApp
import com.mechanicel.tomsdarts.online.LeaderboardRepository
import com.mechanicel.tomsdarts.online.LocalAccount
import com.mechanicel.tomsdarts.online.OnlineError
import com.mechanicel.tomsdarts.online.OnlineException
import com.mechanicel.tomsdarts.online.UploadResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel des Leaderboards (ADR-0046): Umschalter „Alle"/„Freunde", Neu laden
 * und „Statistik teilen" einschalten.
 *
 * Beim Oeffnen werden die eigenen Kennzahlen einmal still hochgeladen (nur wenn
 * Teilen an ist; Fehler bleiben folgenlos). Ohne lokales Konto wird Firebase
 * nicht angefasst.
 *
 * Das ViewModel lebt Activity-weit (Screen-Wechsel ohne Navigation), daher laedt
 * es nicht im `init`, sondern bei jedem Betreten ueber [onScreenEntered].
 */
class LeaderboardViewModel(
    private val account: Flow<LocalAccount?>,
    private val leaderboardRepository: LeaderboardRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<LeaderboardUiState>(LeaderboardUiState.Loading)

    /** Aktueller UI-Zustand der gewaehlten Ansicht. */
    val uiState: StateFlow<LeaderboardUiState> = _uiState.asStateFlow()

    private val _tab = MutableStateFlow(LeaderboardTab.ALL)

    /** Gewaehlte Ansicht. */
    val tab: StateFlow<LeaderboardTab> = _tab.asStateFlow()

    /** „Statistik teilen" ist an (Hinweis mit Einschalt-Button, wenn nicht). */
    val shareStats: StateFlow<Boolean> = account
        .map { it?.shareStats == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialValue = true)

    private val _message = MutableStateFlow<LeaderboardMessage?>(null)

    /** Noch nicht angezeigte Meldung (Snackbar) oder `null`. */
    val message: StateFlow<LeaderboardMessage?> = _message.asStateFlow()

    private var loadJob: Job? = null
    private var uploadedOnOpen = false

    /**
     * Beim Betreten des Screens aufrufen: jedes Betreten gilt als „Oeffnen"
     * (stiller Upload, ADR-0046) und laedt die gewaehlte Ansicht neu, damit
     * Aenderungen seit dem letzten Besuch (z.B. Teilen eingeschaltet) sichtbar
     * werden. Eine geladene Liste bleibt dabei stehen, sonst wird „Laden"
     * gezeigt. Waehrend einer laufenden Aktion passiert nichts.
     */
    fun onScreenEntered() {
        val current = _uiState.value
        if (current is LeaderboardUiState.Content && current.busy) return
        uploadedOnOpen = false
        load(keepContent = true)
    }

    /** Laedt die gewaehlte Ansicht neu (auch „Erneut versuchen"). */
    fun refresh() {
        val current = _uiState.value
        if (current is LeaderboardUiState.Content && current.busy) return
        load(keepContent = true)
    }

    /** Wechselt die Ansicht und laedt sie. */
    fun selectTab(tab: LeaderboardTab) {
        if (tab == _tab.value) return
        _tab.value = tab
        load(keepContent = false)
    }

    /** Schaltet „Statistik teilen" ein (hochladen) und laedt danach neu. */
    fun enableSharing() {
        val current = _uiState.value as? LeaderboardUiState.Content ?: return
        if (current.busy) return
        _uiState.value = current.copy(busy = true)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                _message.value = when (leaderboardRepository.setShareStats(true)) {
                    UploadResult.UPLOADED -> LeaderboardMessage.SHARED
                    UploadResult.NO_PROFILE -> LeaderboardMessage.NEEDS_PROFILE
                    else -> null
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                // Teilen bleibt an; offline lohnt kein Neuladen (Upload folgt spaeter).
                _message.value =
                    if (error.isOffline()) LeaderboardMessage.SHARE_PENDING else LeaderboardMessage.SHARE_FAILED
                _uiState.value = current.copy(busy = false)
                return@launch
            }
            loadRows(keepContent = true)
        }
    }

    /** Quittiert die angezeigte Meldung. */
    fun onMessageShown() {
        _message.value = null
    }

    private fun load(keepContent: Boolean) {
        loadJob?.cancel()
        val current = _uiState.value
        _uiState.value = if (keepContent && current is LeaderboardUiState.Content) {
            current.copy(busy = true)
        } else {
            LeaderboardUiState.Loading
        }
        loadJob = viewModelScope.launch { loadRows(keepContent) }
    }

    private suspend fun loadRows(keepContent: Boolean) {
        try {
            val local = account.first()
            if (local == null) {
                _uiState.value = LeaderboardUiState.SignedOut
                return
            }
            if (!uploadedOnOpen) {
                uploadedOnOpen = true
                uploadSilently()
            }
            val rows = when (_tab.value) {
                LeaderboardTab.ALL -> leaderboardRepository.loadGlobal(local.uid)
                LeaderboardTab.FRIENDS -> leaderboardRepository.loadFriends(local.uid)
            }
            _uiState.value = LeaderboardUiState.Content(rows)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            val current = _uiState.value
            if (keepContent && current is LeaderboardUiState.Content) {
                // Bereits geladene Liste stehen lassen, nur melden.
                _uiState.value = current.copy(busy = false)
                _message.value =
                    if (error.isOffline()) LeaderboardMessage.NETWORK_ERROR else LeaderboardMessage.LOAD_FAILED
            } else {
                _uiState.value = LeaderboardUiState.Error(offline = error.isOffline())
            }
        }
    }

    /** Upload beim Oeffnen (best effort, ADR-0046): Fehler blockieren das Laden nicht. */
    private suspend fun uploadSilently() {
        try {
            leaderboardRepository.uploadIfEnabled()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            // still: die Liste wird trotzdem geladen
        }
    }

    private fun Exception.isOffline(): Boolean = (this as? OnlineException)?.error == OnlineError.NETWORK

    companion object {
        /** Factory mit Repositories aus dem [AppContainer] (lazy, kein Firebase beim Bauen). */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as TomsDartsApp
                LeaderboardViewModel(
                    account = app.container.accountRepository.account,
                    leaderboardRepository = app.container.leaderboardRepository,
                )
            }
        }
    }
}
