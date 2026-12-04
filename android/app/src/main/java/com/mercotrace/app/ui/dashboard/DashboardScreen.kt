package com.mercotrace.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mercotrace.app.data.Change
import com.mercotrace.app.data.Dashboard
import com.mercotrace.app.data.Session
import com.mercotrace.app.data.apiCall
import com.mercotrace.app.ui.components.AppCard
import com.mercotrace.app.ui.components.BarChart
import com.mercotrace.app.ui.components.ErrorBox
import com.mercotrace.app.ui.components.Loading
import com.mercotrace.app.ui.components.roleLabel
import com.mercotrace.app.ui.sessionViewModel
import com.mercotrace.app.ui.theme.BrandGradient
import com.mercotrace.app.ui.theme.LocalExtra
import com.mercotrace.app.util.formatDateTime
import com.mercotrace.app.util.greeting
import com.mercotrace.app.util.timeAgo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class DashUi(val loading: Boolean = true, val refreshing: Boolean = false, val data: Dashboard? = null, val error: String? = null)

class DashboardViewModel(private val session: Session) : ViewModel() {
    private val _ui = MutableStateFlow(DashUi())
    val ui = _ui.asStateFlow()

    init {
        viewModelScope.launch { session.mandiId.distinctUntilChanged().collect { load() } }
        viewModelScope.launch {
            session.changes.collect { c ->
                if (c is Change.Dashboard || c is Change.All || c is Change.Users || c is Change.Commodities) load(silent = true)
            }
        }
    }

    fun load(silent: Boolean = false, pull: Boolean = false) {
        if (!silent) _ui.value = _ui.value.copy(loading = _ui.value.data == null, refreshing = pull, error = null)
        viewModelScope.launch {
            apiCall { session.api.dashboard(session.mandiId.value) }
                .onSuccess { _ui.value = DashUi(loading = false, data = it) }
                .onFailure { _ui.value = _ui.value.copy(loading = false, refreshing = false, error = it.message) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(onOpen: (String) -> Unit) {
    val vm = sessionViewModel { DashboardViewModel(it) }
    val ui by vm.ui.collectAsState()
    val x = LocalExtra.current
    val chartColor = if (x.dark) Color(0xFF818CF8) else Color(0xFF6366F1)

    PullToRefreshBox(isRefreshing = ui.refreshing, onRefresh = { vm.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        when {
            ui.loading -> Loading()
            ui.data == null -> Column(Modifier.padding(16.dp)) { ErrorBox(ui.error ?: "Could not load", onRetry = { vm.load() }) }
            else -> {
                val d = ui.data!!
                LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BrandGradient).padding(20.dp)) {
                            Text("${greeting()},", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
                            Text(d.user.fullName, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill(roleLabel(d.user.role))
                                Pill(d.mandi?.name ?: "No mandi selected")
                            }
                            Text("Signed in ${formatDateTime(d.user.lastLoginAt)}", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                    item {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(6.dp)) {
                                Quick(Icons.Outlined.Settings, "Commodity Settings", "Rates, deductions & charges") { onOpen("commodities") }
                                Quick(Icons.Outlined.Group, "Profiles", "Traders & staff accounts") { onOpen("profiles") }
                                Quick(Icons.Outlined.Person, "My Profile", "Your details & password") { onOpen("profile/me") }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Stat(Icons.Outlined.Inventory2, d.totals["commodities"] ?: 0, "Commodities", Color(0xFF6366F1), Modifier.weight(1f))
                                Stat(Icons.Outlined.CheckCircle, d.totals["commodities_configured"] ?: 0, "Rate configured", Color(0xFF10B981), Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Stat(Icons.Outlined.Group, d.totals["active_profiles"] ?: 0, "Active profiles", Color(0xFF8B5CF6), Modifier.weight(1f))
                                Stat(Icons.Outlined.ShowChart, d.totals["changes_today"] ?: 0, "Changes today", Color(0xFFF59E0B), Modifier.weight(1f))
                            }
                        }
                    }
                    item {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Row {
                                    Text("Changes in the last 14 days", fontWeight = FontWeight.Bold, color = x.text, modifier = Modifier.weight(1f))
                                    Text("${d.activityByDay.sumOf { it.count }} total", fontSize = 12.sp, color = x.textMuted)
                                }
                                Text("Settings and profile changes from the website and the app", fontSize = 12.sp, color = x.textMuted)
                                BarChart(d.activityByDay.map { it.count }, d.activityByDay.map { it.label }, chartColor, Modifier.padding(top = 14.dp))
                            }
                        }
                    }
                    item {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Recent activity", fontWeight = FontWeight.Bold, color = x.text)
                                if (d.recentActivity.isEmpty()) Text("No activity yet.", color = x.textMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                                d.recentActivity.forEach { a ->
                                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Top) {
                                        Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(x.line), contentAlignment = Alignment.Center) {
                                            Icon(if (a.client == "android") Icons.Outlined.Smartphone else Icons.Outlined.Computer, null, tint = x.textSoft, modifier = Modifier.size(16.dp))
                                        }
                                        Column(Modifier.padding(start = 10.dp)) {
                                            Text(a.summary, fontSize = 14.sp, color = x.text, fontWeight = FontWeight.Medium)
                                            Text("${a.userName ?: "Deleted user"} · ${timeAgo(a.createdAt)}", fontSize = 12.sp, color = x.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Commodity configuration", fontWeight = FontWeight.Bold, color = x.text)
                                val total = d.totals["commodities"] ?: 0
                                d.commodityConfig.forEach { c -> Meter(c.label, c.count, total, chartColor) }
                            }
                        }
                    }
                    item {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Team", fontWeight = FontWeight.Bold, color = x.text)
                                Text("${d.totals["profiles"] ?: 0} profiles · ${d.totals["active_profiles"] ?: 0} active", fontSize = 12.sp, color = x.textMuted)
                                d.profilesByRole.forEach { r -> Meter(roleLabel(r.role) + "s", r.count, d.totals["profiles"] ?: 0, chartColor) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String) {
    Text(text, color = Color.White, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 4.dp))
}

@Composable
private fun Quick(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    val x = LocalExtra.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x1A6366F1)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color(0xFF6366F1), modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = x.text, fontSize = 15.sp)
            Text(sub, fontSize = 12.sp, color = x.textMuted)
        }
        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = x.textMuted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Stat(icon: ImageVector, value: Int, label: String, tint: Color, modifier: Modifier) {
    val x = LocalExtra.current
    AppCard(modifier) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.padding(start = 10.dp)) {
                Text("$value", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = x.text)
                Text(label, fontSize = 12.sp, color = x.textMuted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Meter(label: String, count: Int, total: Int, color: Color) {
    val x = LocalExtra.current
    Column(Modifier.padding(top = 12.dp)) {
        Row {
            Text(label, fontSize = 13.sp, color = x.text, modifier = Modifier.weight(1f))
            Text(if (total > 0 && label.isNotEmpty()) "$count / $total" else "$count", fontSize = 13.sp, color = x.textSoft)
        }
        LinearProgressIndicator(
            progress = { if (total > 0) count.toFloat() / total else 0f },
            color = color, trackColor = x.line, drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp).height(8.dp).clip(RoundedCornerShape(50)),
        )
    }
}
