package com.mercotrace.app.data

import android.content.Context
import com.mercotrace.app.realtime.RealtimeClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What changed, so open screens know whether to reload. */
sealed interface Change {
    data class Commodities(val mandiId: Int?, val commodityId: Int?, val fromOtherDevice: Boolean) : Change
    data class Users(val userId: Int?) : Change
    data object Mandis : Change
    data object Dashboard : Change
    data object All : Change
}

/**
 * App-wide state: who is signed in, which mandi is selected, the realtime connection,
 * and a bus of [Change]s that ViewModels listen to.
 */
class Session(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val tokens = TokenStore(context)
    val network = Network(tokens) { scope.launch(Dispatchers.Main) { onSignedOut() } }
    val api: ApiService get() = network.api
    val realtime = RealtimeClient(context, network, tokens, scope) { scope.launch { logout() } }

    private val _user = MutableStateFlow(restoreUser())
    val user: StateFlow<User?> = _user.asStateFlow()

    private val _mandis = MutableStateFlow<List<Mandi>>(emptyList())
    val mandis: StateFlow<List<Mandi>> = _mandis.asStateFlow()

    private val _mandiId = MutableStateFlow<Int?>(tokens.selectedMandiId.takeIf { it > 0 })
    val mandiId: StateFlow<Int?> = _mandiId.asStateFlow()

    private val _changes = MutableSharedFlow<Change>(extraBufferCapacity = 64)
    val changes: SharedFlow<Change> = _changes

    /** Short messages for a snackbar ("Commodity updated from the website"). */
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notices: SharedFlow<String> = _notices

    val darkMode = MutableStateFlow(tokens.darkMode)

    init {
        scope.launch { realtime.events.collect { onEvent(it) } }
        scope.launch { realtime.resync.collect { refreshAfterReconnect() } }
        if (_user.value != null && tokens.refreshToken != null) startSignedIn()
    }

    private fun restoreUser(): User? = try {
        tokens.cachedUserJson?.let { AppJson.decodeFromString(User.serializer(), it) }
            ?.takeIf { tokens.refreshToken != null }
    } catch (_: Exception) {
        null
    }

    suspend fun login(username: String, password: String): Result<User> {
        val r = apiCall { api.login(LoginRequest(username.trim(), password)) }
        return r.map { t ->
            tokens.save(t.accessToken, t.refreshToken)
            setUser(t.user)
            startSignedIn()
            t.user
        }
    }

    suspend fun logout() {
        val rt = tokens.refreshToken
        if (rt != null) apiUnit { api.logout(RefreshRequest(rt)) }
        tokens.clear()
        scope.launch(Dispatchers.Main) { onSignedOut() }
    }

    private fun onSignedOut() {
        realtime.stop()
        tokens.clear()
        _user.value = null
        _mandis.value = emptyList()
    }

    private fun startSignedIn() {
        realtime.start()
        scope.launch {
            loadMandis()
            apiCall { api.me() }.onSuccess { setUser(it) }
        }
    }

    fun setUser(u: User) {
        _user.value = u
        tokens.cachedUserJson = AppJson.encodeToString(User.serializer(), u)
    }

    suspend fun loadMandis() {
        apiCall { api.mandis() }.onSuccess { list ->
            _mandis.value = list
            val cur = _mandiId.value
            if (cur == null || list.none { it.id == cur }) selectMandi(list.firstOrNull()?.id)
        }
    }

    fun selectMandi(id: Int?) {
        _mandiId.value = id
        tokens.selectedMandiId = id ?: -1
    }

    fun setDark(v: Boolean) {
        darkMode.value = v
        tokens.darkMode = v
    }

    fun notify(message: String) {
        _notices.tryEmit(message)
    }

    fun emit(change: Change) {
        _changes.tryEmit(change)
    }

    fun onForeground() {
        if (_user.value == null) return
        realtime.ensureConnected()
        refreshAfterReconnect()
    }

    private fun refreshAfterReconnect() {
        scope.launch {
            apiCall { api.me() }.onSuccess { setUser(it) }
            loadMandis()
            _changes.emit(Change.All)
        }
    }

    private fun where(origin: String?) = when {
        origin == null -> "another device"
        origin.startsWith("web") -> "the website"
        origin.startsWith("android") -> "another phone"
        else -> "another device"
    }

    private suspend fun onEvent(e: RealtimeEvent) {
        val mine = e.origin == tokens.clientId
        val verb = e.type.substringAfter('.', "updated")
        when (e.entity) {
            "commodity" -> {
                if (!mine) {
                    _changes.emit(Change.Commodities(e.mandiId, e.entityId, fromOtherDevice = true))
                    _notices.emit("Commodity settings $verb from ${where(e.origin)}")
                }
                _changes.emit(Change.Dashboard)
            }
            "user" -> {
                if (!mine) {
                    _changes.emit(Change.Users(e.entityId))
                    _notices.emit("Profile $verb from ${where(e.origin)}")
                }
                _changes.emit(Change.Dashboard)
                if (e.entityId == _user.value?.id && e.type == "user.updated") {
                    apiCall { api.me() }.onSuccess { setUser(it) }
                    loadMandis()
                }
            }
            "mandi" -> {
                loadMandis()
                _changes.emit(Change.Mandis)
            }
        }
    }
}
