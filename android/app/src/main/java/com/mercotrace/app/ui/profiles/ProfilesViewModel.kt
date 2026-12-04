package com.mercotrace.app.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mercotrace.app.data.Change
import com.mercotrace.app.data.ChangePasswordRequest
import com.mercotrace.app.data.Mandi
import com.mercotrace.app.data.Session
import com.mercotrace.app.data.User
import com.mercotrace.app.data.UserCreate
import com.mercotrace.app.data.UserUpdate
import com.mercotrace.app.data.apiCall
import com.mercotrace.app.data.apiUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ListUi(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val items: List<User> = emptyList(),
    val error: String? = null,
    val search: String = "",
    val role: String? = null,
    val status: String? = null,
)

class ProfilesViewModel(private val session: Session) : ViewModel() {
    private val _ui = MutableStateFlow(ListUi())
    val ui = _ui.asStateFlow()
    private var searchJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            session.changes.collect { if (it is Change.Users || it is Change.All) load(silent = true) }
        }
    }

    fun load(silent: Boolean = false, pull: Boolean = false) {
        if (!silent) _ui.value = _ui.value.copy(loading = _ui.value.items.isEmpty() && !pull, refreshing = pull, error = null)
        val st = _ui.value
        viewModelScope.launch {
            apiCall { session.api.users(st.search.trim().ifEmpty { null }, st.role, st.status) }
                .onSuccess { _ui.value = _ui.value.copy(loading = false, refreshing = false, items = it.items, error = null) }
                .onFailure { _ui.value = _ui.value.copy(loading = false, refreshing = false, error = it.message) }
        }
    }

    fun setSearch(v: String) {
        _ui.value = _ui.value.copy(search = v)
        searchJob?.cancel()
        searchJob = viewModelScope.launch { delay(300); load(silent = true) }
    }

    fun setRole(r: String?) { _ui.value = _ui.value.copy(role = r); load(silent = true) }
    fun setStatus(s: String?) { _ui.value = _ui.value.copy(status = s); load(silent = true) }
    fun clearFilters() { _ui.value = _ui.value.copy(search = "", role = null, status = null); load(silent = true) }
}

data class DetailUi(val loading: Boolean = true, val user: User? = null, val error: String? = null, val notFound: Boolean = false)

class ProfileDetailViewModel(private val session: Session, private val idArg: String) : ViewModel() {
    private val _ui = MutableStateFlow(DetailUi())
    val ui = _ui.asStateFlow()
    val userId: Int? get() = if (idArg == "me") session.user.value?.id else idArg.toIntOrNull()

    init {
        load()
        viewModelScope.launch {
            session.changes.collect { c ->
                if ((c is Change.Users && (c.userId == null || c.userId == userId)) || c is Change.All) load(silent = true)
            }
        }
    }

    fun load(silent: Boolean = false) {
        val id = userId ?: return
        if (!silent) _ui.value = _ui.value.copy(loading = _ui.value.user == null)
        viewModelScope.launch {
            apiCall { session.api.user(id) }
                .onSuccess { _ui.value = DetailUi(loading = false, user = it) }
                .onFailure { e ->
                    val nf = (e as? com.mercotrace.app.data.ApiException)?.status == 404
                    _ui.value = _ui.value.copy(loading = false, error = e.message, notFound = nf)
                }
        }
    }

    fun delete(onDone: (Boolean) -> Unit) {
        val u = _ui.value.user ?: return
        viewModelScope.launch {
            apiUnit { session.api.deleteUser(u.id) }
                .onSuccess { session.notify("${u.fullName} deleted"); session.emit(Change.Users(u.id)); onDone(true) }
                .onFailure { session.notify(it.message ?: "Could not delete profile"); onDone(false) }
        }
    }

    fun changePassword(current: String, new: String, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            apiUnit { session.api.changePassword(ChangePasswordRequest(current, new)) }
                .onSuccess { session.notify("Password changed"); onResult(null) }
                .onFailure { onResult(it.message) }
        }
    }

    fun onSaved(u: User) {
        _ui.value = DetailUi(loading = false, user = u)
        if (u.id == session.user.value?.id) session.setUser(u)
    }
}

/** Shared by the add/edit dialog. */
class ProfileFormViewModel(private val session: Session) : ViewModel() {
    val mandis = MutableStateFlow<List<Mandi>>(emptyList())

    init {
        viewModelScope.launch { apiCall { session.api.mandis() }.onSuccess { mandis.value = it } }
    }

    fun create(body: UserCreate, onResult: (User?, String?) -> Unit) {
        viewModelScope.launch {
            apiCall { session.api.createUser(body) }
                .onSuccess { session.notify("Profile for ${it.fullName} created"); session.emit(Change.Users(it.id)); onResult(it, null) }
                .onFailure { onResult(null, it.message) }
        }
    }

    fun update(id: Int, body: UserUpdate, onResult: (User?, String?) -> Unit) {
        viewModelScope.launch {
            apiCall { session.api.updateUser(id, body) }
                .onSuccess { session.notify("Profile updated"); session.emit(Change.Users(it.id)); onResult(it, null) }
                .onFailure { onResult(null, it.message) }
        }
    }
}
