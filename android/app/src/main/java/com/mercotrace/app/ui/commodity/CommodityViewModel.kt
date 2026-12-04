package com.mercotrace.app.ui.commodity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mercotrace.app.data.ApiException
import com.mercotrace.app.data.Change
import com.mercotrace.app.data.Commodity
import com.mercotrace.app.data.CommodityCreate
import com.mercotrace.app.data.CommodityStats
import com.mercotrace.app.data.Session
import com.mercotrace.app.data.apiCall
import com.mercotrace.app.data.apiUnit
import com.mercotrace.app.domain.Draft
import com.mercotrace.app.domain.Errors
import com.mercotrace.app.domain.toDraft
import com.mercotrace.app.domain.toUpdate
import com.mercotrace.app.domain.validate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class Editor(
    val base: Commodity,
    val draft: Draft,
    val baseSig: String,
    val showErrors: Boolean = false,
    val saving: Boolean = false,
    val conflict: Commodity? = null,
) {
    val dirty get() = draft.signature() != baseSig
    val errors: Errors get() = if (showErrors) validate(draft) else Errors()

    companion object {
        fun of(c: Commodity): Editor {
            val d = c.toDraft()
            return Editor(c, d, d.signature())
        }
    }
}

data class CommodityUi(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val items: List<Commodity> = emptyList(),
    val stats: CommodityStats? = null,
    val error: String? = null,
    val editor: Editor? = null,
    val mandiId: Int? = null,
)

class CommodityViewModel(private val session: Session) : ViewModel() {
    private val _ui = MutableStateFlow(CommodityUi())
    val ui = _ui.asStateFlow()

    val canEdit get() = session.user.value?.role != "staff"

    init {
        viewModelScope.launch {
            session.mandiId.distinctUntilChanged().collect {
                _ui.value = CommodityUi(loading = true, mandiId = it)
                load()
            }
        }
        viewModelScope.launch {
            session.changes.collect { c ->
                when (c) {
                    is Change.Commodities -> if (c.mandiId == null || c.mandiId == _ui.value.mandiId) load(silent = true)
                    is Change.All -> load(silent = true)
                    else -> Unit
                }
            }
        }
    }

    fun load(silent: Boolean = false, pull: Boolean = false) {
        val mandi = session.mandiId.value
        if (mandi == null) {
            _ui.value = _ui.value.copy(loading = false, refreshing = false, items = emptyList(), stats = null)
            return
        }
        if (!silent) _ui.value = _ui.value.copy(loading = _ui.value.items.isEmpty() && !pull, refreshing = pull, error = null)
        viewModelScope.launch {
            apiCall { session.api.commodities(mandi) }
                .onSuccess { list ->
                    if (session.mandiId.value != mandi) return@onSuccess
                    val cur = _ui.value.editor
                    val ed: Editor? = if (cur == null) null else {
                        val latest = list.items.firstOrNull { it.id == cur.base.id }
                        when {
                            latest == null -> {
                                session.notify("The commodity you had open was deleted on another device")
                                null
                            }
                            latest.version > cur.base.version && !cur.dirty -> Editor.of(latest)
                            latest.version > cur.base.version -> cur.copy(conflict = latest)
                            else -> cur
                        }
                    }
                    _ui.value = _ui.value.copy(loading = false, refreshing = false, items = list.items, stats = list.stats, error = null, editor = ed)
                }
                .onFailure { _ui.value = _ui.value.copy(loading = false, refreshing = false, error = it.message) }
        }
    }

    fun open(c: Commodity) {
        _ui.value = _ui.value.copy(editor = Editor.of(c))
    }

    fun close() {
        _ui.value = _ui.value.copy(editor = null)
    }

    fun edit(transform: (Draft) -> Draft) {
        val ed = _ui.value.editor ?: return
        _ui.value = _ui.value.copy(editor = ed.copy(draft = transform(ed.draft)))
    }

    fun discard() {
        val ed = _ui.value.editor ?: return
        _ui.value = _ui.value.copy(editor = Editor.of(ed.base))
    }

    fun loadLatest() {
        val c = _ui.value.editor?.conflict ?: return
        _ui.value = _ui.value.copy(editor = Editor.of(c))
    }

    fun keepMine() {
        val ed = _ui.value.editor ?: return
        val c = ed.conflict ?: return
        _ui.value = _ui.value.copy(editor = ed.copy(base = c, conflict = null))
        session.notify("Your edits are kept. Save to overwrite the other change.")
    }

    /** Returns false (and shows errors) if validation fails. */
    fun save(): Boolean {
        val ed = _ui.value.editor ?: return false
        if (!validate(ed.draft).isEmpty) {
            _ui.value = _ui.value.copy(editor = ed.copy(showErrors = true))
            session.notify("Please fix the highlighted fields")
            return false
        }
        _ui.value = _ui.value.copy(editor = ed.copy(saving = true, showErrors = true))
        viewModelScope.launch {
            apiCall { session.api.updateCommodity(ed.base.id, ed.draft.toUpdate(ed.base.name, ed.base.version)) }
                .onSuccess { saved ->
                    val items = _ui.value.items.map { if (it.id == saved.id) saved else it }
                    _ui.value = _ui.value.copy(items = items, stats = statsOf(items), editor = Editor.of(saved))
                    session.notify("${saved.name} settings saved")
                    session.emit(Change.Dashboard)
                }
                .onFailure { e ->
                    val cur = _ui.value.editor?.copy(saving = false)
                    _ui.value = _ui.value.copy(editor = cur)
                    session.notify(e.message ?: "Could not save settings")
                    if (e is ApiException && e.status == 409 && e.message.contains("another device")) {
                        apiCall { session.api.commodity(ed.base.id) }.onSuccess { latest ->
                            _ui.value.editor?.let { _ui.value = _ui.value.copy(editor = it.copy(conflict = latest)) }
                        }
                    }
                }
        }
        return true
    }

    fun add(name: String, onResult: (String?) -> Unit) {
        val mandi = session.mandiId.value ?: return onResult("Select a mandi first")
        val n = name.trim().replace(Regex("\\s+"), " ")
        if (n.isEmpty()) return onResult("Commodity name is required")
        if (n.length > 60) return onResult("Use at most 60 characters")
        viewModelScope.launch {
            apiCall { session.api.createCommodity(CommodityCreate(mandi, n)) }
                .onSuccess { c ->
                    val items = _ui.value.items + c
                    _ui.value = _ui.value.copy(items = items, stats = statsOf(items), editor = Editor.of(c))
                    session.notify("${c.name} added — now set its rate and charges")
                    onResult(null)
                }
                .onFailure { onResult(it.message) }
        }
    }

    fun delete(c: Commodity, onDone: () -> Unit) {
        viewModelScope.launch {
            apiUnit { session.api.deleteCommodity(c.id) }
                .onSuccess {
                    val items = _ui.value.items.filter { it.id != c.id }
                    val ed = _ui.value.editor?.takeIf { it.base.id != c.id }
                    _ui.value = _ui.value.copy(items = items, stats = statsOf(items), editor = ed)
                    session.notify("${c.name} deleted")
                }
                .onFailure { session.notify(it.message ?: "Could not delete") }
            onDone()
        }
    }

    private fun statsOf(items: List<Commodity>) = CommodityStats(
        commodities = items.size,
        withHsn = items.count { !it.hsnCode.isNullOrEmpty() },
        deductionEnabled = items.count { it.deductionEnabled },
        hamaliEnabled = items.count { it.hamaliEnabled },
    )
}
