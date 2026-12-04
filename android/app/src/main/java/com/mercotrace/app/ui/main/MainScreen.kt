package com.mercotrace.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mercotrace.app.realtime.RealtimeStatus
import com.mercotrace.app.ui.commodity.CommoditiesScreen
import com.mercotrace.app.ui.components.Avatar
import com.mercotrace.app.ui.components.LogoMark
import com.mercotrace.app.ui.components.initials
import com.mercotrace.app.ui.components.roleLabel
import com.mercotrace.app.ui.dashboard.DashboardScreen
import com.mercotrace.app.ui.profiles.ProfileDetailScreen
import com.mercotrace.app.ui.profiles.ProfilesScreen
import com.mercotrace.app.ui.session
import com.mercotrace.app.ui.theme.BrandGradient
import com.mercotrace.app.ui.theme.LocalExtra
import com.mercotrace.app.ui.theme.SidebarGradient
import kotlinx.coroutines.launch

private data class NavItem(val route: String, val label: String, val icon: ImageVector, val section: String)

private val NAV = listOf(
    NavItem("dashboard", "Home", Icons.Outlined.Home, "MAIN"),
    NavItem("profiles", "Profiles", Icons.Outlined.Group, "MAIN"),
    NavItem("commodities", "Commodity Settings", Icons.Outlined.Settings, "OPERATIONS"),
)

private fun titleFor(route: String?) = when {
    route == null || route == "dashboard" -> "Dashboard"
    route == "commodities" -> "Commodity Settings"
    route.startsWith("profile/") -> "Profile Details"
    route == "profiles" -> "Profiles"
    else -> ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(dark: Boolean, onToggleDark: () -> Unit) {
    val s = session()
    val nav = rememberNavController()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val status by s.realtime.status.collectAsState()
    val x = LocalExtra.current

    LaunchedEffect(Unit) { s.notices.collect { snack.showSnackbar(it) } }

    fun go(r: String) {
        scope.launch { drawer.close() }
        nav.navigate(r) {
            popUpTo("dashboard") { saveState = false }
            launchSingleTop = true
        }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = Color.Transparent, modifier = Modifier.width(280.dp)) {
                Sidebar(route, onNavigate = ::go, onSignOut = { scope.launch { drawer.close(); s.logout() } })
            }
        },
    ) {
        Scaffold(
            containerColor = x.canvas,
            snackbarHost = { SnackbarHost(snack) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawer.open() } }) { Icon(Icons.Outlined.Menu, "Open menu", tint = x.textSoft) }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(titleFor(route), fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = x.text, modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier.size(8.dp).clip(CircleShape).background(
                                    when (status) {
                                        RealtimeStatus.LIVE -> Color(0xFF10B981)
                                        RealtimeStatus.CONNECTING -> Color(0xFFFBBF24)
                                        RealtimeStatus.OFFLINE -> Color(0xFFF43F5E)
                                    },
                                ),
                            )
                        }
                    },
                    actions = {
                        MandiButton()
                        IconButton(onClick = onToggleDark) {
                            Icon(if (dark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, "Toggle dark mode", tint = x.textSoft)
                        }
                        UserMenu(onProfile = { go("profile/me") }, onSignOut = { scope.launch { s.logout() } })
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = x.card),
                )
            },
        ) { pad ->
            Column(Modifier.padding(pad)) {
                if (status == RealtimeStatus.OFFLINE) {
                    Text(
                        "Connection lost. Changes from other devices will appear when it reconnects.",
                        fontSize = 12.sp, color = Color(0xFF92400E),
                        modifier = Modifier.fillMaxWidth().background(Color(0xFFFEF3C7)).padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                AppNavHost(nav)
            }
        }
    }
}

@Composable
private fun AppNavHost(nav: NavHostController) {
    NavHost(nav, startDestination = "dashboard") {
        composable("dashboard") { DashboardScreen(onOpen = { nav.navigate(it) { launchSingleTop = true } }) }
        composable("commodities") { CommoditiesScreen() }
        composable("profiles") { ProfilesScreen(onOpen = { id -> nav.navigate("profile/$id") }) }
        composable("profile/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            ProfileDetailScreen(idArg = entry.arguments?.getString("id") ?: "me", onBack = { nav.popBackStack() })
        }
    }
}

@Composable
private fun Sidebar(route: String?, onNavigate: (String) -> Unit, onSignOut: () -> Unit) {
    Column(Modifier.fillMaxHeight().fillMaxWidth().background(SidebarGradient).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.2f))
                    .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) { LogoMark(Modifier.size(width = 24.dp, height = 16.dp)) }
            Column(Modifier.padding(start = 12.dp)) {
                Text("Mercotrace", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Smart Mandi Platform", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            var last = ""
            NAV.forEach { item ->
                if (item.section != last) {
                    last = item.section
                    Text(item.section, color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp))
                }
                val active = route == item.route || (item.route == "profiles" && route?.startsWith("profile/") == true)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(14.dp))
                        .then(if (active) Modifier.background(Color.White.copy(alpha = 0.25f)).border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(14.dp)) else Modifier)
                        .clickable { onNavigate(item.route) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                        Icon(item.icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Text(item.label, color = Color.White.copy(alpha = if (active) 1f else 0.88f), fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    if (active) Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                }
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onSignOut).padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = Color.White)
            Text("Sign out", color = Color.White, fontSize = 15.sp, modifier = Modifier.padding(start = 14.dp))
        }
    }
}

@Composable
private fun MandiButton() {
    val s = session()
    val mandis by s.mandis.collectAsState()
    val mandiId by s.mandiId.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier.padding(end = 2.dp).size(40.dp).clip(RoundedCornerShape(12.dp)).background(BrandGradient).clickable { open = true },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Apartment, "Select mandi", tint = Color.White, modifier = Modifier.size(20.dp)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text("SELECT MANDI", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = LocalExtra.current.textMuted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            if (mandis.isEmpty()) DropdownMenuItem(text = { Text("No mandi assigned yet") }, onClick = { open = false }, enabled = false)
            mandis.forEach { m ->
                DropdownMenuItem(
                    text = { Text(m.name) },
                    leadingIcon = { Icon(Icons.Outlined.Apartment, null) },
                    trailingIcon = { if (m.id == mandiId) Icon(Icons.Outlined.Check, null) },
                    onClick = { s.selectMandi(m.id); open = false },
                )
            }
        }
    }
}

@Composable
private fun UserMenu(onProfile: () -> Unit, onSignOut: () -> Unit) {
    val s = session()
    val user by s.user.collectAsState()
    var open by remember { mutableStateOf(false) }
    val u = user ?: return
    Box(Modifier.padding(end = 8.dp)) {
        Box(Modifier.clip(CircleShape).clickable { open = true }) { Avatar(initials(u.fullName), size = 36.dp) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(u.fullName, fontWeight = FontWeight.Bold)
                Text("@${u.username} · ${roleLabel(u.role)}", fontSize = 12.sp, color = LocalExtra.current.textMuted)
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("My profile") }, leadingIcon = { Icon(Icons.Outlined.Person, null) }, onClick = { open = false; onProfile() })
            DropdownMenuItem(
                text = { Text("Sign out", color = Color(0xFFE11D48)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = Color(0xFFE11D48)) },
                onClick = { open = false; onSignOut() },
            )
        }
    }
}
