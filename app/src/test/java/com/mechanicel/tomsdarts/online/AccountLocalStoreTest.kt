package com.mechanicel.tomsdarts.online

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/** Tests fuer [AccountLocalStore] (ADR-0044) gegen einen In-Memory-DataStore. */
class AccountLocalStoreTest {

    private val dataStore = InMemoryPreferencesDataStore()
    private val store = AccountLocalStore(dataStore)

    @Test
    fun ohneLoginKeinKonto() = runTest {
        assertNull(store.account.first())
    }

    @Test
    fun saveAccountSpeichertUidUndEmail() = runTest {
        store.saveAccount(AccountUser("u1", "a@b.de"))

        assertEquals(LocalAccount("u1", "a@b.de", null), store.account.first())
    }

    @Test
    fun emailNullEntferntAlteEmail() = runTest {
        store.saveAccount(AccountUser("u1", "a@b.de"))
        store.saveAccount(AccountUser("u1", null))

        assertEquals(LocalAccount("u1", null, null), store.account.first())
    }

    @Test
    fun linkPlayerVerknuepftSpieler() = runTest {
        store.saveAccount(AccountUser("u1", null))
        store.linkPlayer(7)

        assertEquals(7L, store.account.first()?.linkedPlayerId)
    }

    @Test
    fun linkPlayerOhneKontoIstNoOp() = runTest {
        store.linkPlayer(7)

        assertNull(store.account.first())
    }

    @Test
    fun gleicheUidBehaeltVerknuepfung() = runTest {
        store.saveAccount(AccountUser("u1", null))
        store.linkPlayer(7)

        store.saveAccount(AccountUser("u1", "neu@b.de"))

        assertEquals(LocalAccount("u1", "neu@b.de", 7), store.account.first())
    }

    @Test
    fun andereUidVerwirftVerknuepfung() = runTest {
        store.saveAccount(AccountUser("u1", null))
        store.linkPlayer(7)

        store.saveAccount(AccountUser("u2", null))

        assertEquals(LocalAccount("u2", null, null), store.account.first())
    }

    @Test
    fun clearEntferntKontoUndVerknuepfung() = runTest {
        store.saveAccount(AccountUser("u1", null))
        store.linkPlayer(7)

        store.clear()

        assertNull(store.account.first())
    }

    @Test
    fun lesefehlerGiltAlsNichtAngemeldet() = runTest {
        store.saveAccount(AccountUser("u1", null))
        dataStore.failReads = true

        assertNull(store.account.first())
    }

    @Test(expected = IOException::class)
    fun schreibfehlerWirdGeworfen() = runTest {
        dataStore.failWrites = true

        store.saveAccount(AccountUser("u1", null))
    }
}
