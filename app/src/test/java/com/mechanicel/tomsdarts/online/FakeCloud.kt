package com.mechanicel.tomsdarts.online

/**
 * In-Memory-Fake der Firestore-Stores (ADR-0045): bildet `users`/`profiles`,
 * `friendCodes`, `friendRequests` und `friendships` als Maps ab. [failure]
 * laesst jeden Aufruf mit dieser Ausnahme scheitern (z.B. offline); [calls]
 * protokolliert alle Aufrufe.
 */
class FakeCloud : CloudProfileStore, FriendsStore {
    val calls = mutableListOf<String>()
    var failure: OnlineException? = null

    /** Haelt [upsertProfile] an, bis das Deferred erfuellt ist (Zwischenzustaende pruefen). */
    var upsertGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    /** uid -> Profil (users + profiles in einem). */
    val profiles = mutableMapOf<String, PublicProfile>()
    val codes = mutableMapOf<String, String>()
    val requests = mutableSetOf<Pair<String, String>>()
    val friendships = mutableSetOf<String>()

    private var nextCode = 0

    private fun call(name: String) {
        calls += name
        failure?.let { throw it }
    }

    /** Legt einen fremden Nutzer mit festem [code] an. */
    fun addUser(uid: String, name: String, code: String) {
        profiles[uid] = PublicProfile(uid, name, code)
        codes[code] = uid
    }

    override suspend fun upsertProfile(uid: String, displayName: String): String {
        call("upsert:$uid:$displayName")
        upsertGate?.await()
        val existing = profiles[uid]
        val code = existing?.friendCode ?: generateFreeCode()
        codes[code] = uid
        profiles[uid] = PublicProfile(uid, displayName, code)
        return code
    }

    private fun generateFreeCode(): String {
        var code: String
        do {
            code = "MEMBER2" + FriendCodes.ALPHABET[nextCode++ % FriendCodes.ALPHABET.length]
        } while (code in codes)
        return code
    }

    override suspend fun uidForFriendCode(code: String): String? {
        call("lookup:$code")
        return codes[code]
    }

    override suspend fun publicProfile(uid: String): PublicProfile? {
        call("profile:$uid")
        return profiles[uid]
    }

    override suspend fun deleteProfile(uid: String) {
        call("deleteProfile:$uid")
        profiles.remove(uid)?.let { codes.remove(it.friendCode) }
    }

    override suspend fun friendUids(uid: String): List<String> {
        call("friends:$uid")
        return friendships.mapNotNull { id ->
            val (a, b) = id.split("_")
            when (uid) {
                a -> b
                b -> a
                else -> null
            }
        }
    }

    override suspend fun incomingRequestUids(uid: String): List<String> {
        call("incoming:$uid")
        return requests.filter { it.second == uid }.map { it.first }
    }

    override suspend fun outgoingRequestUids(uid: String): List<String> {
        call("outgoing:$uid")
        return requests.filter { it.first == uid }.map { it.second }
    }

    override suspend fun areFriends(a: String, b: String): Boolean {
        call("areFriends:$a:$b")
        return FriendIds.friendship(a, b) in friendships
    }

    override suspend fun requestExists(from: String, to: String): Boolean {
        call("requestExists:$from:$to")
        return (from to to) in requests
    }

    override suspend fun createRequest(from: String, to: String) {
        call("createRequest:$from:$to")
        requests += from to to
    }

    override suspend fun acceptRequest(from: String, to: String) {
        call("accept:$from:$to")
        check((from to to) in requests) { "keine Anfrage" }
        friendships += FriendIds.friendship(from, to)
        requests -= from to to
        requests -= to to from
    }

    override suspend fun deleteRequest(from: String, to: String) {
        call("deleteRequest:$from:$to")
        requests -= from to to
    }

    override suspend fun removeFriendship(a: String, b: String) {
        call("removeFriendship:$a:$b")
        friendships -= FriendIds.friendship(a, b)
    }

    override suspend fun deleteAllFor(uid: String) {
        call("deleteAllFor:$uid")
        friendships.removeAll { uid in it.split("_") }
        requests.removeAll { it.first == uid || it.second == uid }
    }
}
