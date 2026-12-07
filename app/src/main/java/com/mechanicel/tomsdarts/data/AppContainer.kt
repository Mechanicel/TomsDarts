package com.mechanicel.tomsdarts.data

import android.content.Context
import com.mechanicel.tomsdarts.R
import com.mechanicel.tomsdarts.data.repository.MatchRepository
import com.mechanicel.tomsdarts.data.repository.PlayerRepository
import com.mechanicel.tomsdarts.data.repository.StatsRepository
import com.mechanicel.tomsdarts.data.settings.SettingsRepository
import com.mechanicel.tomsdarts.data.settings.settingsDataStore
import com.mechanicel.tomsdarts.online.AccountLocalStore
import com.mechanicel.tomsdarts.online.AccountRepository
import com.mechanicel.tomsdarts.online.CredentialManagerGoogleIdTokenSource
import com.mechanicel.tomsdarts.online.FirebaseAuthGateway
import com.mechanicel.tomsdarts.online.GoogleIdTokenSource
import com.mechanicel.tomsdarts.online.accountDataStore

/**
 * Minimaler, manueller DI-Container (bewusst ohne DI-Framework). Baut die
 * lokale [TomsDartsDatabase] und stellt die Repositories bereit.
 *
 * Einziger Einstiegspunkt fuer die spaetere UI-/ViewModel-Schicht. Der Kern
 * bleibt rein lokal (offline-first); die optionale Online-Schicht (ADR-0044)
 * ist lazy verdrahtet und fasst Firebase erst nach aktivem Login an.
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    private val database: TomsDartsDatabase = TomsDartsDatabase.getInstance(context)

    /** Repository fuer Spieler. */
    val playerRepository: PlayerRepository by lazy {
        PlayerRepository(database.playerDao())
    }

    /** Repository fuer Matches und deren Legs/Turns/Throws/Teilnehmer. */
    val matchRepository: MatchRepository by lazy {
        MatchRepository(
            matchDao = database.matchDao(),
            legDao = database.legDao(),
            turnDao = database.turnDao(),
            throwDao = database.throwDao(),
            matchPlayerDao = database.matchPlayerDao(),
        )
    }

    /** Lesendes Repository fuer Analytics (throw-level-Auswertungen, ADR-0034). */
    val statsRepository: StatsRepository by lazy {
        StatsRepository(database.statsDao())
    }

    /** Repository der lokalen App-Einstellungen (DataStore Preferences, ADR-0040). */
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext.settingsDataStore)
    }

    /**
     * Konto-Repository der optionalen Online-Schicht (ADR-0044). Das Erzeugen
     * initialisiert Firebase NICHT; das passiert erst im [FirebaseAuthGateway]
     * beim ersten Zugriff (aktiver Login bzw. bestehendes Konto).
     */
    val accountRepository: AccountRepository by lazy {
        AccountRepository(
            localStore = AccountLocalStore(appContext.accountDataStore),
            authGateway = FirebaseAuthGateway(appContext),
        )
    }

    /** Google-Login ueber den Credential Manager (Web-Client-ID aus google-services.json). */
    val googleIdTokenSource: GoogleIdTokenSource by lazy {
        CredentialManagerGoogleIdTokenSource(
            context = appContext,
            serverClientId = appContext.getString(R.string.default_web_client_id),
        )
    }
}
