package com.mercotrace.app.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mercotrace.app.BuildConfig
import com.mercotrace.app.data.Session
import com.mercotrace.app.ui.components.LogoMark
import com.mercotrace.app.ui.sessionViewModel
import com.mercotrace.app.ui.theme.Brand
import com.mercotrace.app.ui.theme.LoginGradient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LoginUi(val loading: Boolean = false, val error: String? = null)

class LoginViewModel(private val session: Session) : ViewModel() {
    private val _ui = MutableStateFlow(LoginUi())
    val ui = _ui.asStateFlow()

    fun login(username: String, password: String) {
        if (_ui.value.loading) return
        _ui.value = LoginUi(loading = true)
        viewModelScope.launch {
            session.login(username, password)
                .onSuccess { _ui.value = LoginUi() }
                .onFailure { _ui.value = LoginUi(error = it.message ?: "Sign in failed") }
        }
    }
}

@Composable
fun LoginScreen(dark: Boolean, onToggleDark: () -> Unit) {
    val vm = sessionViewModel { LoginViewModel(it) }
    val ui by vm.ui.collectAsState()
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var show by rememberSaveable { mutableStateOf(false) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val uErr = if (touched && username.isBlank()) "Username is required" else null
    val pErr = if (touched && password.isEmpty()) "Password is required" else null

    fun submit() {
        touched = true
        if (username.isBlank() || password.isEmpty()) return
        focus.clearFocus()
        vm.login(username, password)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(LoginGradient)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0x33405AE0), Color(0x00000000), Color(0x447E4AC8)))),
    ) {
        Row(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "v${BuildConfig.VERSION_NAME}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 2.dp),
            )
            IconButton(onClick = onToggleDark) {
                Icon(if (dark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, "Toggle dark mode", tint = Color.White)
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.height(72.dp))
            Box(
                Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.15f))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) { LogoMark(Modifier.size(width = 44.dp, height = 30.dp)) }
            Text("Welcome Back", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 22.dp))
            Text("Sign in to your Mercotrace account", color = Color.White.copy(alpha = 0.78f), fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))

            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (ui.error != null) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x40F43F5E)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Warning, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(ui.error!!, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                GlassField(
                    value = username, onChange = { username = it.take(40) }, placeholder = "Username", error = uErr,
                    leading = { Icon(Icons.Outlined.Person, null, tint = Brand.copy(alpha = 0.7f)) },
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                    actions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                )
                GlassField(
                    value = password, onChange = { password = it.take(128) }, placeholder = "Password", error = pErr,
                    leading = { Icon(Icons.Outlined.Lock, null, tint = Brand.copy(alpha = 0.7f)) },
                    trailing = {
                        IconButton(onClick = { show = !show }) {
                            Icon(if (show) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (show) "Hide password" else "Show password", tint = Brand.copy(alpha = 0.7f))
                        }
                    },
                    visual = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    actions = KeyboardActions(onDone = { submit() }),
                )
                Box(
                    Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.88f))
                        .clickable(enabled = !ui.loading) { submit() },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (ui.loading) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = Brand, strokeWidth = 2.dp)
                            Text("  Signing in…", color = Brand, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("Sign In ", color = Brand, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Brand, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Text("Accounts are created by your administrator.", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }

            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(top = 48.dp, bottom = 28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) { LogoMark(Modifier.size(width = 26.dp, height = 18.dp)) }
                    Text("Mercotrace", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                }
                Text("Smart Commodity\nTrading Platform", color = Color.White, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Text(
                    "Digitize your mandi operations — arrivals, auctions, billing & settlements in one place.",
                    color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    error: String?,
    leading: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    visual: VisualTransformation = VisualTransformation.None,
    keyboard: KeyboardOptions,
    actions: KeyboardActions,
) {
    Column {
        TextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            placeholder = { Text(placeholder, color = Brand.copy(alpha = 0.5f)) },
            leadingIcon = leading,
            trailingIcon = trailing,
            visualTransformation = visual,
            keyboardOptions = keyboard,
            keyboardActions = actions,
            isError = error != null,
            shape = RoundedCornerShape(14.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White.copy(alpha = 0.92f),
                errorContainerColor = Color.White.copy(alpha = 0.92f),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                focusedTextColor = Color(0xFF1F2340),
                unfocusedTextColor = Color(0xFF1F2340),
                errorTextColor = Color(0xFF1F2340),
                cursorColor = Brand,
            ),
            modifier = Modifier.fillMaxWidth().then(
                if (error != null) Modifier.border(1.5.dp, Color(0xFFFDA4AF), RoundedCornerShape(14.dp)) else Modifier,
            ),
        )
        if (error != null) Text(error, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
    }
}

