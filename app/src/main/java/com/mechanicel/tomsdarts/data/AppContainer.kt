package com.mechanicel.tomsdarts.data

import android.content.Context
import com.mechanicel.tomsdarts.BuildConfig
import com.mechanicel.tomsdarts.R
import com.mechanicel.tomsdarts.game.GameModeCatalog
import com.mechanicel.tomsdarts.data.repository.MatchRepository
import com.mechanicel.tomsdarts.data.repository.PlayerRepository
import com.mechanicel.tomsdarts.data.repository.StatsRepository
import com.mechanicel.tomsdarts.data.settings.SettingsRepository
import com.mechanicel.tomsdarts.data.settings.settingsDataStore
import com.mechanicel.tomsdarts.online.AccountLocalStore
import com.mechanicel.tomsdarts.online.AccountRepository
import com.mechanicel.tomsdarts.online.CloudAccountCleaner
import com.mechanicel.tomsdarts.online.CloudProfileStore
import com.mechanicel.tomsdarts.online.CredentialManagerGoogleIdTokenSource
import com.mechanicel.tomsdarts.online.FirebaseAuthGateway
import com.mechanicel.tomsdarts.online.FirestoreCloudProfileStore
import com.mechanicel.tomsdarts.online.FirestoreFriendsStore
import com.mechanicel.tomsdarts.online.FriendsRepository
import com.mechanicel.tomsdarts.online.FriendsStore
import com.mechanicel.tomsdarts.online.GoogleMobileAdsGateway
import com.mechanicel.tomsdarts.online.OnlineAds
import com.mechanicel.tomsdarts.online.FirestoreLeaderboardStore
import com.mechanicel.tomsdarts.online.GoogleIdTokenSource
import com.mechanicel.tomsdarts.online.LazyFirebase
import com.mechanicel.tomsdarts.online.LeaderboardAutoUpload
import com.mechanicel.tomsdarts.online.LeaderboardRepository
import com.mechanicel.tomsdarts.online.LeaderboardStore
import com.mechanicel.tomsdarts.online.MatchFinishedListener
import com.mechanicel.tomsdarts.online.PlayerNameSource
import com.mechanicel.tomsdarts.online.X01LegsSource
import com.mechanicel.tomsdarts.online.accountDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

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
            localStore = accountLocalStore,
            authGateway = FirebaseAuthGateway(firebase),
            cloudDataCleaner = CloudAccountCleaner(cloudProfileStore, friendsStore, leaderboardRepository),
            cloudProfileStore = cloudProfileStore,
        )
    }

    /**
     * Freunde der optionalen Online-Schicht (ADR-0045). Wie alle Firestore-Stores
     * lazy: Firestore wird erst beim ersten Aufruf initialisiert.
     */
    val friendsRepository: FriendsRepository by lazy {
        FriendsRepository(cloudProfileStore, friendsStore)
    }

    /**
     * Stats-Upload + Leaderboard (ADR-0046). Ohne Konto bzw. bei ausgeschaltetem
     * „Statistik teilen" werden die Stores nie angefasst (kein Firebase).
     */
    val leaderboardRepository: LeaderboardRepository by lazy {
        LeaderboardRepository(
            localStore = accountLocalStore,
            playerNames = PlayerNameSource { id -> playerRepository.getPlayer(id)?.name },
            legsSource = X01LegsSource { id -> statsRepository.legsForPlayer(id, GameModeCatalog.X01) },
            leaderboardStore = leaderboardStore,
            friendsStore = friendsStore,
        )
    }

    /** Hook nach einem beendeten X01-Match: stiller Leaderboard-Upload (best effort). */
    val matchFinishedListener: MatchFinishedListener by lazy {
        LeaderboardAutoUpload(leaderboardRepository, applicationScope)
    }

    /**
     * Werbung der Online-Schicht (ADR-0047). Ohne lokales Konto wird das
     * [GoogleMobileAdsGateway] nie erzeugt - kein UMP, kein Mobile Ads SDK, kein Netz.
     */
    val onlineAds: OnlineAds by lazy {
        OnlineAds(
            isSignedIn = { accountLocalStore.account.first() != null },
            gatewayProvider = { GoogleMobileAdsGateway(appContext, BuildConfig.ADMOB_BANNER_UNIT_ID) },
        )
    }

    /** App-weiter Scope fuer Hintergrundarbeit, die Screens ueberdauern darf. */
    private val applicationScope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    /** Lokaler Konto-Zustand (DataStore `account`, ADR-0044). */
    private val accountLocalStore: AccountLocalStore by lazy {
        AccountLocalStore(appContext.accountDataStore)
    }

    /** Gemeinsamer lazy Firebase-Zugang; das Erzeugen initialisiert nichts. */
    private val firebase: LazyFirebase by lazy { LazyFirebase(appContext) }

    private val cloudProfileStore: CloudProfileStore by lazy { FirestoreCloudProfileStore(firebase) }

    private val friendsStore: FriendsStore by lazy { FirestoreFriendsStore(firebase) }

    private val leaderboardStore: LeaderboardStore by lazy { FirestoreLeaderboardStore(firebase) }

    /** Google-Login ueber den Credential Manager (Web-Client-ID aus google-services.json). */
    val googleIdTokenSource: GoogleIdTokenSource by lazy {
        CredentialManagerGoogleIdTokenSource(
            context = appContext,
            serverClientId = appContext.getString(R.string.default_web_client_id),
        )
    }
}
