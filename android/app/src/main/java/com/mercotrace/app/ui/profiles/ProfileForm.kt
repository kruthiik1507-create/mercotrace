package com.mercotrace.app.ui.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mercotrace.app.data.User
import com.mercotrace.app.data.UserCreate
import com.mercotrace.app.data.UserUpdate
import com.mercotrace.app.ui.components.AppField
import com.mercotrace.app.ui.components.BrandSwitch
import com.mercotrace.app.ui.components.ErrorBox
import com.mercotrace.app.ui.components.ErrorText
import com.mercotrace.app.ui.components.GradientButton
import com.mercotrace.app.ui.components.roleLabel
import com.mercotrace.app.ui.sessionViewModel
import com.mercotrace.app.ui.theme.LocalExtra

private val USERNAME = Regex("^[a-zA-Z0-9._-]{3,40}$")
private val PHONE = Regex("^[6-9]\\d{9}$")
private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

private fun strong(p: String) = p.length >= 8 && p.any { it.isLetter() } && p.any { it.isDigit() }
private fun cleanPhone(p: String) = p.replace(Regex("[\\s-]"), "").removePrefix("+91")

/** Full-screen add / edit profile form. [user] null = create (admins only). */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileFormDialog(user: User?, adminMode: Boolean, onDismiss: () -> Unit, onSaved: (User) -> Unit) {
    val vm = sessionViewModel(key = "form-${user?.id ?: "new"}") { ProfileFormViewModel(it) }
    val mandis by vm.mandis.collectAsState()
    val x = LocalExtra.current
    val creating = user == null

    var username by remember { mutableStateOf(user?.username ?: "") }
    var fullName by remember { mutableStateOf(user?.fullName ?: "") }
    var phone by remember { mutableStateOf(user?.phone ?: "") }
    var email by remember { mutableStateOf(user?.email ?: "") }
    var role by remember { mutableStateOf(user?.role ?: "trader") }
    var active by remember { mutableStateOf(user?.isActive ?: true) }
    var mandiIds by remember { mutableStateOf(user?.mandis?.map { it.id }?.toSet() ?: emptySet()) }
    var password by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var serverErr by remember { mutableStateOf<String?>(null) }

    val errs = buildMap {
        if (creating && !USERNAME.matches(username.trim())) put("username", "3–40 characters: letters, numbers, dot, dash or underscore")
        if (fullName.trim().replace(Regex("\\s+"), " ").length < 2) put("fullName", "Full name is required")
        if (email.isNotBlank() && !EMAIL.matches(email.trim())) put("email", "Enter a valid email address")
        if (phone.isNotBlank() && !PHONE.matches(cleanPhone(phone))) put("phone", "Enter a valid 10-digit mobile number")
        if ((creating || (adminMode && password.isNotEmpty())) && !strong(password)) put("password", "At least 8 characters with letters and numbers")
        if (adminMode && role != "admin" && mandiIds.isEmpty()) put("mandis", "Select at least one mandi")
    }
    fun err(k: String) = if (touched) errs[k] else null

    fun submit() {
        touched = true
        serverErr = null
        if (errs.isNotEmpty()) return
        busy = true
        val done: (User?, String?) -> Unit = { u, e ->
            busy = false
            if (u != null) { onSaved(u); onDismiss() } else serverErr = e
        }
        val em = email.trim().ifEmpty { null }
        val ph = phone.trim().ifEmpty { null }
        if (creating) {
            vm.create(UserCreate(username.trim().lowercase(), password, fullName.trim(), em, ph, role, active, mandiIds.sorted()), done)
        } else {
            vm.update(
                user!!.id,
                UserUpdate(user.version, fullName.trim(), em, ph, role, active, mandiIds.sorted(), if (adminMode && password.isNotEmpty()) password else null),
                done,
            )
        }
    }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(x.canvas).imePadding()) {
            TopAppBar(
                title = { Text(if (creating) "Add Profile" else "Edit Profile", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onDismiss, enabled = !busy) { Icon(Icons.Outlined.Close, "Close") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = x.card),
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                serverErr?.let { ErrorBox(it) }
                AppField(fullName, { fullName = it.take(120) }, label = "Full name *", placeholder = "e.g. Ravi Kumar", error = err("fullName"))
                AppField(
                    username, { username = it.lowercase().take(40) }, label = if (creating) "Username *" else "Username",
                    placeholder = "e.g. ravi.k", enabled = creating, error = err("username"), keyboardType = KeyboardType.Ascii,
                )
                Text(if (creating) "Used to sign in. Cannot be changed later." else "Username cannot be changed.", fontSize = 12.sp, color = x.textMuted)
                AppField(phone, { phone = it.take(16) }, label = "Mobile number", placeholder = "10-digit mobile", error = err("phone"), keyboardType = KeyboardType.Phone)
                AppField(email, { email = it.take(254) }, label = "Email", placeholder = "name@example.com", error = err("email"), keyboardType = KeyboardType.Email)

                if (adminMode) {
                    Column {
                        Text("Role *", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = x.textSoft, modifier = Modifier.padding(bottom = 6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("admin", "trader", "staff").forEach { r -> Selectable(roleLabel(r), role == r, Modifier.weight(1f)) { role = r } }
                        }
                        Text(
                            when (role) {
                                "staff" -> "Staff can view commodity settings but not change them."
                                "admin" -> "Admins manage profiles and all mandis."
                                else -> "Traders can manage commodity settings of their mandis."
                            },
                            fontSize = 12.sp, color = x.textMuted, modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    AppField(
                        password, { password = it.take(128) }, label = if (creating) "Password *" else "Reset password",
                        placeholder = if (creating) "At least 8 characters" else "Leave blank to keep current",
                        error = err("password"), keyboardType = KeyboardType.Password,
                        visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                        trailing = {
                            IconButton(onClick = { showPw = !showPw }) {
                                Icon(if (showPw) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (showPw) "Hide password" else "Show password")
                            }
                        },
                    )
                    Column {
                        Text(
                            if (role == "admin") "Mandi access (admins can access every mandi)" else "Mandi access *",
                            fontSize = 12.sp, fontWeight = FontWeight.Medium, color = x.textSoft, modifier = Modifier.padding(bottom = 6.dp),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            mandis.forEach { m ->
                                val on = m.id in mandiIds
                                Selectable(m.name, on) { mandiIds = if (on) mandiIds - m.id else mandiIds + m.id }
                            }
                        }
                        err("mandis")?.let { ErrorText(it) }
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(x.card).border(1.dp, x.line, RoundedCornerShape(14.dp)).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Active account", fontWeight = FontWeight.SemiBold, color = x.text)
                            Text("Inactive profiles cannot sign in on the website or the app.", fontSize = 12.sp, color = x.textMuted)
                        }
                        BrandSwitch(active, { active = it })
                    }
                }
            }
            Box(Modifier.fillMaxWidth().background(x.card).navigationBarsPadding().padding(12.dp)) {
                GradientButton(if (creating) "Create Profile" else "Save Changes", onClick = ::submit, loading = busy, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Selectable(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val x = LocalExtra.current
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(if (selected) Color(0x1F6366F1) else x.card)
            .border(1.dp, if (selected) Color(0xFF818CF8) else x.line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (selected) Color(0xFF4F46E5) else x.textSoft, maxLines = 1)
    }
}
