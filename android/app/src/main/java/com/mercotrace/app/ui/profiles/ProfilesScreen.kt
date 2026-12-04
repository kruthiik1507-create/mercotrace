package com.mercotrace.app.ui.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mercotrace.app.ui.components.AppCard
import com.mercotrace.app.ui.components.AppField
import com.mercotrace.app.ui.components.Avatar
import com.mercotrace.app.ui.components.Chip
import com.mercotrace.app.ui.components.ConfirmDialog
import com.mercotrace.app.ui.components.EmptyState
import com.mercotrace.app.ui.components.ErrorBox
import com.mercotrace.app.ui.components.GradientButton
import com.mercotrace.app.ui.components.Loading
import com.mercotrace.app.ui.components.RoleChip
import com.mercotrace.app.ui.components.SecondaryButton
import com.mercotrace.app.ui.components.initials
import com.mercotrace.app.ui.components.roleLabel
import com.mercotrace.app.ui.session
import com.mercotrace.app.ui.sessionViewModel
import com.mercotrace.app.ui.theme.BrandGradient
import com.mercotrace.app.ui.theme.LocalExtra
import com.mercotrace.app.util.formatDateTime
import com.mercotrace.app.util.timeAgo

@Composable
fun StatusChip(active: Boolean) {
    if (active) Chip("Active", Color(0x1F10B981), Color(0xFF047857)) else Chip("Inactive", Color(0x1FF43F5E), Color(0xFFBE123C))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilesScreen(onOpen: (String) -> Unit) {
    val vm = sessionViewModel { ProfilesViewModel(it) }
    val ui by vm.ui.collectAsState()
    val s = session()
    val me by s.user.collectAsState()
    val isAdmin = me?.isAdmin == true
    var adding by remember { mutableStateOf(false) }
    val x = LocalExtra.current
    val filtered = ui.search.isNotBlank() || ui.role != null || ui.status != null

    PullToRefreshBox(isRefreshing = ui.refreshing, onRefresh = { vm.load(pull = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Group, null, tint = Color(0xFF6366F1), modifier = Modifier.size(20.dp))
                        Text("Profiles", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = x.text, modifier = Modifier.padding(start = 8.dp))
                    }
                    Text("Traders and staff who can sign in to the website and the Android app", fontSize = 13.sp, color = x.textSoft)
                }
            }
            if (isAdmin) item { GradientButton("Add Profile", onClick = { adding = true }, icon = Icons.Outlined.PersonAdd, modifier = Modifier.fillMaxWidth()) }
            item {
                AppField(
                    ui.search, vm::setSearch, placeholder = "Search name, username, phone or email",
                    leading = { Icon(Icons.Outlined.Search, null, tint = x.textMuted) },
                )
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip("All roles", ui.role == null) { vm.setRole(null) }
                    listOf("admin", "trader", "staff").forEach { r -> FilterChip(roleLabel(r), ui.role == r) { vm.setRole(if (ui.role == r) null else r) } }
                    Box(Modifier.size(width = 1.dp, height = 28.dp).background(x.line).align(Alignment.CenterVertically))
                    FilterChip("Active", ui.status == "active") { vm.setStatus(if (ui.status == "active") null else "active") }
                    FilterChip("Inactive", ui.status == "inactive") { vm.setStatus(if (ui.status == "inactive") null else "inactive") }
                }
            }
            when {
                ui.loading -> item { Loading() }
                ui.error != null && ui.items.isEmpty() -> item { ErrorBox(ui.error!!, onRetry = { vm.load() }) }
                ui.items.isEmpty() -> item {
                    val clear: (@Composable () -> Unit)? = if (filtered) {
                        { SecondaryButton("Clear filters", onClick = vm::clearFilters) }
                    } else null
                    EmptyState(
                        Icons.Outlined.Group,
                        if (filtered) "No matching profiles" else "No profiles yet",
                        if (filtered) "Try a different search or clear the filters." else "Add traders and staff so they can sign in.",
                        action = clear,
                    )
                }
                else -> item { Text("${ui.items.size} profile${if (ui.items.size == 1) "" else "s"}", fontSize = 12.sp, color = x.textMuted, modifier = Modifier.padding(start = 4.dp)) }
            }
            items(ui.items, key = { it.id }) { u ->
                AppCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().clickable { onOpen(u.id.toString()) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(initials(u.fullName), size = 42.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(u.fullName + if (u.id == me?.id) " (you)" else "", fontWeight = FontWeight.SemiBold, color = x.text, maxLines = 1)
                            Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                RoleChip(u.role)
                                if (!u.isActive) StatusChip(false)
                                Text("@${u.username}", fontSize = 12.sp, color = x.textMuted, maxLines = 1)
                            }
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = x.textMuted)
                    }
                }
            }
        }
    }

    if (adding) ProfileFormDialog(user = null, adminMode = true, onDismiss = { adding = false }, onSaved = { vm.load(silent = true) })
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val x = LocalExtra.current
    Text(
        text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = if (selected) Color.White else x.textSoft,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .then(if (selected) Modifier.background(BrandGradient) else Modifier.background(x.card).border(1.dp, x.line, RoundedCornerShape(50)))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
fun ProfileDetailScreen(idArg: String, onBack: () -> Unit) {
    val vm = sessionViewModel(key = "profile-$idArg") { ProfileDetailViewModel(it, idArg) }
    val ui by vm.ui.collectAsState()
    val s = session()
    val me by s.user.collectAsState()
    val x = LocalExtra.current
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteBusy by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onBack).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = x.textSoft, modifier = Modifier.size(18.dp))
            Text("All profiles", color = x.textSoft, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp))
        }
        when {
            ui.loading -> Loading()
            ui.user == null -> Box(Modifier.padding(12.dp)) {
                if (ui.notFound) EmptyState(Icons.Outlined.Person, "Profile not found", "It may have been deleted on another device.")
                else ErrorBox(ui.error ?: "Could not load profile", onRetry = { vm.load() })
            }
            else -> {
                val u = ui.user!!
                val isSelf = u.id == me?.id
                val isAdmin = me?.isAdmin == true
                LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        AppCard(Modifier.fillMaxWidth()) {
                            Column {
                                Box(Modifier.fillMaxWidth().height(84.dp).background(BrandGradient))
                                Column(Modifier.padding(16.dp)) {
                                    Avatar(initials(u.fullName), size = 72.dp, square = true)
                                    Text(u.fullName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = x.text, modifier = Modifier.padding(top = 10.dp))
                                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("@${u.username}", fontSize = 13.sp, color = x.textMuted)
                                        RoleChip(u.role)
                                        StatusChip(u.isActive)
                                    }
                                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (isAdmin || isSelf) SecondaryButton("Edit", onClick = { editing = true }, icon = Icons.Outlined.Edit, modifier = Modifier.weight(1f))
                                        if (isSelf) SecondaryButton("Password", onClick = { pw = true }, icon = Icons.Outlined.Key, modifier = Modifier.weight(1f))
                                        if (isAdmin && !isSelf) SecondaryButton("Delete", onClick = { deleting = true }, icon = Icons.Outlined.DeleteOutline, color = Color(0xFFE11D48), modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                    item {
                        InfoCard("CONTACT") {
                            InfoRow(Icons.Outlined.Phone, "Mobile", u.phone ?: "—")
                            InfoRow(Icons.Outlined.Email, "Email", u.email ?: "—")
                        }
                    }
                    item {
                        InfoCard("ACCESS") {
                            InfoRow(Icons.Outlined.Badge, "Role", roleLabel(u.role))
                            InfoRow(Icons.Outlined.Apartment, "Mandis", if (u.role == "admin") "All mandis" else u.mandis.joinToString { it.name }.ifEmpty { "None assigned" })
                            InfoRow(Icons.Outlined.Schedule, "Last sign-in", u.lastLoginAt?.let { "${formatDateTime(it)} (${timeAgo(it)})" } ?: "Never")
                            InfoRow(Icons.Outlined.Person, "Profile created", formatDateTime(u.createdAt))
                        }
                    }
                }
                if (editing) ProfileFormDialog(user = u, adminMode = isAdmin, onDismiss = { editing = false }, onSaved = vm::onSaved)
                if (deleting) ConfirmDialog(
                    title = "Delete profile?",
                    message = "This permanently deletes ${u.fullName} (@${u.username}). They will be signed out of the website and the app immediately.",
                    loading = deleteBusy,
                    onConfirm = { deleteBusy = true; vm.delete { ok -> deleteBusy = false; deleting = false; if (ok) onBack() } },
                    onDismiss = { deleting = false },
                )
                if (pw) ChangePasswordDialog(onDismiss = { pw = false }) { cur, new, cb -> vm.changePassword(cur, new, cb) }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable () -> Unit) {
    val x = LocalExtra.current
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = x.textSoft)
            content()
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, label: String, value: String) {
    val x = LocalExtra.current
    Column {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x1A6366F1)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color(0xFF6366F1), modifier = Modifier.size(18.dp))
            }
            Column(Modifier.padding(start = 12.dp)) {
                Text(label, fontSize = 12.sp, color = x.textMuted)
                Text(value, fontSize = 15.sp, color = x.text, fontWeight = FontWeight.Medium)
            }
        }
        HorizontalDivider(color = x.line)
    }
}

@Composable
private fun ChangePasswordDialog(onDismiss: () -> Unit, onSubmit: (String, String, (String?) -> Unit) -> Unit) {
    var cur by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var errs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Change password", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppField(cur, { cur = it }, label = "Current password", error = errs["cur"], visualTransformation = PasswordVisualTransformation())
                AppField(new, { new = it }, label = "New password", error = errs["new"], visualTransformation = PasswordVisualTransformation())
                AppField(new2, { new2 = it }, label = "Confirm new password", error = errs["new2"], visualTransformation = PasswordVisualTransformation())
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                val e = buildMap {
                    if (cur.isEmpty()) put("cur", "Enter your current password")
                    if (new.length < 8 || new.none { it.isLetter() } || new.none { it.isDigit() }) put("new", "At least 8 characters with letters and numbers")
                    if (new != new2) put("new2", "Passwords do not match")
                }
                errs = e
                if (e.isEmpty()) {
                    busy = true
                    onSubmit(cur, new) { err -> busy = false; if (err == null) onDismiss() else errs = mapOf("cur" to err) }
                }
            }) { Text("Change") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } },
    )
}
