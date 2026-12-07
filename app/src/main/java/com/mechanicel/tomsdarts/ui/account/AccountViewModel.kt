package com.mechanicel.tomsdarts.ui.account

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mechanicel.tomsdarts.TomsDartsApp
import com.mechanicel.tomsdarts.data.entity.Player
import com.mechanicel.tomsdarts.data.repository.PlayerRepository
import com.mechanicel.tomsdarts.online.AccountRepository
import com.mechanicel.tomsdarts.online.GoogleIdTokenResult
import com.mechanicel.tomsdarts.online.GoogleIdTokenSource
import com.mechanicel.tomsdarts.online.LeaderboardRepository
import com.mechanicel.tomsdarts.online.LocalAccount
import com.mechanicel.tomsdarts.online.OnlineAds
import com.mechanicel.tomsdarts.online.OnlineError
import com.mechanicel.tomsdarts.online.OnlineException
import com.mechanicel.tomsdarts.online.PrivacyOptionsResult
import com.mechanicel.tomsdarts.online.UploadResult
import com.mechanicel.tomsdarts.online.resolveDisplayName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ViewModel des Konto-Bildschirms (ADR-0023/0044): Google-Login, Logout,
 * Konto loeschen und Verknuepfung Konto <-> lokaler Spieler.
 *
 * Strikt opt-in: Firebase wird nur ueber das [AccountRepository] angefasst, und
 * das nur bei aktiver Nutzeraktion bzw. wenn lokal bereits ein Konto besteht.
 * Waehrend einer Aktion ([busy]) werden weitere Aktionen ignoriert.
 */
class AccountViewModel(
    private val accountRepository: AccountRepository,
    playerRepository: PlayerRepository,
    private val tokenSource: GoogleIdTokenSource,
    private val leaderboardRepository: LeaderboardRepository,
    private val onlineAds: OnlineAds? = null,
) : ViewModel() {

    private val busy = MutableStateFlow(false)

    /** Reaktiver UI-Zustand aus lokalem Konto, lokalen Spielern und [busy]. */
    val uiState: StateFlow<AccountUiState> = combine(
        accountRepository.account,
        playerRepository.observePlayers(),
        busy,
    ) { account, players, isBusy -> toUiState(account, players, isBusy) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AccountUiState.Loading,
        )

    private val _message = MutableStateFlow<AccountMessage?>(null)

    /** Noch nicht angezeigte Meldung (Snackbar) oder `null`. */
    val message: StateFlow<AccountMessage?> = _message.asStateFlow()

    init {
        // Nur bei lokal gespeichertem Konto wird die Firebase-Sitzung geprueft.
        viewModelScope.launch {
            runAction(failure = null) { accountRepository.verifySession() }
        }
        // Cloud-Profil (ADR-0045) nach Login bzw. Profilwechsel/Umbenennung
        // nachziehen - nur mit lokalem Konto, still bei Fehlern (z.B. offline).
        viewModelScope.launch {
            combine(accountRepository.account, playerRepository.observePlayers()) { account, players ->
                account?.let { resolveDisplayName(it.linkedPlayerId, players)?.let { name -> it.uid to name } }
            }
                .filterNotNull()
                .distinctUntilChanged()
                .collect { (_, name) ->
                    runAction(failure = null) { accountRepository.syncCloudProfile(name) }
                }
        }
    }

    /**
     * Startet den Google-Login. [activityContext] muss ein Activity-Context sein
     * (Credential Manager); er wird nur fuer die Dauer der Anfrage gehalten.
     */
    fun signIn(activityContext: Context) {
        if (!busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                when (val result = tokenSource.requestIdToken(activityContext)) {
                    is GoogleIdTokenResult.Success -> runAction(AccountMessage.SIGN_IN_FAILED) {
                        accountRepository.signIn(result.idToken)
                    }
                    GoogleIdTokenResult.Cancelled -> Unit
                    GoogleIdTokenResult.NoCredential -> _message.value = AccountMessage.NO_GOOGLE_ACCOUNT
                    GoogleIdTokenResult.Failure -> _message.value = AccountMessage.SIGN_IN_FAILED
                }
            } finally {
                busy.value = false
            }
        }
    }

    /** Meldet ab; lokale Daten (Spieler, Matches, Statistik) bleiben erhalten. */
    fun signOut() {
        if (!busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                val ok = runAction(AccountMessage.SIGN_OUT_FAILED) { accountRepository.signOut() }
                if (ok) tokenSource.clearCredentialState()
            } finally {
                busy.value = false
            }
        }
    }

    /**
     * Loescht das Konto. Firebase verlangt eine frische Anmeldung, daher wird
     * vorher erneut ein Google-ID-Token angefordert ([activityContext] wie bei
     * [signIn]). Lokale Daten bleiben erhalten.
     */
    fun deleteAccount(activityContext: Context) {
        if (!busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                when (val result = tokenSource.requestIdToken(activityContext)) {
                    is GoogleIdTokenResult.Success -> {
                        val ok = runAction(AccountMessage.DELETE_FAILED) {
                            accountRepository.deleteAccount(result.idToken)
                        }
                        if (ok) {
                            tokenSource.clearCredentialState()
                            _message.value = AccountMessage.ACCOUNT_DELETED
                        }
                    }
                    GoogleIdTokenResult.Cancelled -> Unit
                    GoogleIdTokenResult.NoCredential,
                    GoogleIdTokenResult.Failure -> _message.value = AccountMessage.DELETE_FAILED
                }
            } finally {
                busy.value = false
            }
        }
    }

    /** Verknuepft den lokalen Spieler [playerId] als „mein Profil" (rein lokal). */
    fun linkPlayer(playerId: Long) {
        viewModelScope.launch {
            runAction(AccountMessage.LINK_FAILED) { accountRepository.linkPlayer(playerId) }
        }
    }

    /**
     * Schaltet „Statistik teilen" um (ADR-0046): an = merken + hochladen,
     * aus = Leaderboard-Eintrag loeschen, dann lokal aus. Offline beim
     * Einschalten bleibt der Schalter an (Upload folgt beim naechsten Trigger);
     * scheitert das Loeschen, bleibt er an.
     */
    fun setShareStats(enabled: Boolean) {
        if (!busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                if (enabled) {
                    try {
                        val result = leaderboardRepository.setShareStats(true)
                        if (result == UploadResult.UPLOADED) _message.value = AccountMessage.SHARE_UPLOADED
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        _message.value =
                            if ((error as? OnlineException)?.error == OnlineError.NETWORK) {
                                AccountMessage.SHARE_PENDING
                            } else {
                                AccountMessage.SHARE_FAILED
                            }
                    }
                } else {
                    runAction(AccountMessage.UNSHARE_FAILED) { leaderboardRepository.setShareStats(false) }
                }
            } finally {
                busy.value = false
            }
        }
    }

    /**
     * Oeffnet die Datenschutz-Optionen der Werbung (UMP, ADR-0047). Nur angemeldet
     * sichtbar; [activity] wird nur fuer die Dauer des Formulars gehalten. Geht der
     * UMP-Callback verloren (z.B. Rotation), endet das Warten nach
     * [AD_PRIVACY_TIMEOUT_MS] still - die Aktionen werden wieder freigegeben und
     * die Activity nicht laenger referenziert.
     */
    fun openAdPrivacyOptions(activity: Activity) {
        val ads = onlineAds ?: return
        if (!busy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                when (withTimeoutOrNull(AD_PRIVACY_TIMEOUT_MS) { ads.openPrivacyOptions(activity) }) {
                    null, PrivacyOptionsResult.SHOWN, PrivacyOptionsResult.SIGNED_OUT -> Unit
                    PrivacyOptionsResult.NOT_REQUIRED -> _message.value = AccountMessage.AD_PRIVACY_NOT_REQUIRED
                    PrivacyOptionsResult.FAILED -> _message.value = AccountMessage.AD_PRIVACY_FAILED
                }
            } finally {
                busy.value = false
            }
        }
    }

    /** Quittiert die angezeigte Meldung. */
    fun onMessageShown() {
        _message.value = null
    }

    /**
     * Fuehrt [block] aus und setzt bei Fehlern die passende Meldung
     * (Netzwerkfehler -> [AccountMessage.NETWORK_ERROR], sonst [failure];
     * `failure == null` = still). Liefert, ob [block] erfolgreich war.
     */
    private suspend fun runAction(failure: AccountMessage?, block: suspend () -> Unit): Boolean =
        try {
            block()
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (online: OnlineException) {
            if (failure != null) {
                _message.value =
                    if (online.error == OnlineError.NETWORK) AccountMessage.NETWORK_ERROR else failure
            }
            false
        } catch (error: Exception) {
            if (failure != null) _message.value = failure
            false
        }

    companion object {
        /** Maximale Wartezeit auf das UMP-Formular der Datenschutz-Optionen. */
        const val AD_PRIVACY_TIMEOUT_MS = 60_000L

        /**
         * Factory, die Repositories und Token-Quelle aus dem [AppContainer] der
         * [TomsDartsApp] bezieht (alles lazy, kein Firebase-Zugriff beim Bauen).
         */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as TomsDartsApp
                AccountViewModel(
                    accountRepository = app.container.accountRepository,
                    playerRepository = app.container.playerRepository,
                    tokenSource = app.container.googleIdTokenSource,
                    leaderboardRepository = app.container.leaderboardRepository,
                    onlineAds = app.container.onlineAds,
                )
            }
        }
    }
}

/** Bildet lokalen Konto-Zustand + Spieler auf den [AccountUiState] ab. */
internal fun toUiState(
    account: LocalAccount?,
    players: List<Player>,
    busy: Boolean,
): AccountUiState {
    if (account == null) return AccountUiState.SignedOut(busy = busy)
    val displayName = resolveDisplayName(account.linkedPlayerId, players)
    return AccountUiState.SignedIn(
        email = account.email,
        players = players,
        // Verknuepfung auf einen geloeschten Spieler gilt als „keiner gewaehlt".
        linkedPlayerId = account.linkedPlayerId.takeIf { displayName != null },
        displayName = displayName,
        busy = busy,
        shareStats = account.shareStats,
    )
}
