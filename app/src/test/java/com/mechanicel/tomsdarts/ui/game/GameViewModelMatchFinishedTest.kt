package com.mechanicel.tomsdarts.ui.game

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mechanicel.tomsdarts.data.TomsDartsDatabase
import com.mechanicel.tomsdarts.data.entity.Player
import com.mechanicel.tomsdarts.data.repository.MatchRepository
import com.mechanicel.tomsdarts.data.repository.PlayerRepository
import com.mechanicel.tomsdarts.delight.DelightRegistry
import com.mechanicel.tomsdarts.game.GameConfig
import com.mechanicel.tomsdarts.game.X01Mode
import com.mechanicel.tomsdarts.online.MatchFinishedListener
import com.mechanicel.tomsdarts.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

/**
 * Post-Match-Hook des [GameViewModel] (ADR-0046): feuert genau einmal nach dem
 * vollstaendig persistierten Match-Sieg, nicht beim Leg-Sieg, und ein
 * werfender Hook stoert das Spiel nicht.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameViewModelMatchFinishedTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var db: TomsDartsDatabase
    private lateinit var matchRepository: MatchRepository
    private lateinit var playerRepository: PlayerRepository

    @Before
    fun setUp() {
        val directExecutor = Executor { it.run() }
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            TomsDartsDatabase::class.java,
        )
            .setQueryExecutor(directExecutor)
            .setTransactionExecutor(directExecutor)
            .allowMainThreadQueries()
            .build()
        matchRepository = MatchRepository(
            matchDao = db.matchDao(),
            legDao = db.legDao(),
            turnDao = db.turnDao(),
            throwDao = db.throwDao(),
            matchPlayerDao = db.matchPlayerDao(),
        )
        playerRepository = PlayerRepository(db.playerDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun players(): List<Long> = listOf(
        db.playerDao().insert(Player(name = "Tom", createdAt = 1L)),
        db.playerDao().insert(Player(name = "Anna", createdAt = 1L)),
    )

    private fun viewModel(ids: List<Long>, legsToWin: Int, listener: MatchFinishedListener) = GameViewModel(
        matchRepository, playerRepository, ids,
        GameConfig(startScore = 40, doubleOut = true, legsToWin = legsToWin, setsToWin = 1),
        X01Mode(), X01UiAdapter(), DelightRegistry.EMPTY, listener,
    )

    private fun GameViewModel<*>.checkoutD20() {
        onToggleDouble()
        onNumber(20)
    }

    @Test
    fun hookFeuertEinmalNachPersistiertemMatchSieg() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        var calls = 0
        val listener = MatchFinishedListener { calls++ }
        val vm = viewModel(players(), legsToWin = 2, listener = listener)
        backgroundScope.launch { vm.uiState.collect {} }
        vm.uiState.first { it is GameUiState.Playing }

        vm.checkoutD20()
        vm.uiState.first { it is GameUiState.LegWon }
        assertEquals("Leg-Sieg loest den Hook nicht aus", 0, calls)

        vm.onNewLeg()
        vm.uiState.first { it is GameUiState.Playing }
        vm.onOut(); vm.onOut(); vm.onOut()
        vm.onContinue()
        vm.checkoutD20()
        vm.uiState.first { it is GameUiState.MatchWon && it.matchId != null }

        assertEquals(1, calls)
        assertNotNull(matchRepository.getMatches().single().endedAt)
    }

    @Test
    fun werfenderHookStoertDasSpielNicht() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val vm = viewModel(players(), legsToWin = 1, listener = { error("kaputt") })
        backgroundScope.launch { vm.uiState.collect {} }
        vm.uiState.first { it is GameUiState.Playing }

        vm.checkoutD20()

        val won = vm.uiState.first { it is GameUiState.MatchWon && it.matchId != null } as GameUiState.MatchWon
        assertEquals("Tom", won.matchWinnerName)
        assertNotNull(matchRepository.getMatches().single().endedAt)
    }
}
