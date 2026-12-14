@file:OptIn(ExperimentalMaterial3Api::class)

package com.scriptboss.animeowl.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.scriptboss.animeowl.AppViewModel
import com.scriptboss.animeowl.R
import com.scriptboss.animeowl.data.Bookmark
import kotlinx.coroutines.launch

@Composable
fun AppRoot(vm: AppViewModel) {
    var screen by rememberSaveable { mutableStateOf("home") }
    var editId by rememberSaveable { mutableStateOf("") }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current

    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    BackHandler(enabled = screen != "home" && drawerState.isClosed) {
        screen = if (screen == "edit") "sites" else "home"
    }

    val openMenu: () -> Unit = { scope.launch { drawerState.open() } }
    val goHome: () -> Unit = { screen = "home" }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            AppDrawer(
                vm = vm,
                current = screen,
                onNavigate = { target ->
                    screen = target
                    scope.launch { drawerState.close() }
                },
                onOpenBookmark = { b ->
                    scope.launch { drawerState.close() }
                    openLink(ctx, b.url)
                },
            )
        },
    ) {
        when (screen) {
            "sites" -> SitesScreen(vm, onMenu = openMenu, onEdit = { id -> editId = id; screen = "edit" })
            "edit" -> EditSiteScreen(vm, editId, onClose = { screen = "sites" })
            "settings" -> SettingsScreen(vm, onMenu = openMenu)
            "about" -> AboutScreen(vm, onBack = goHome)
            else -> HomeScreen(vm, onMenu = openMenu, onOpenSites = { screen = "sites" })
        }
    }

    ChallengeHost(vm.solver, vm.userAgent)
}

@Composable
private fun AppDrawer(
    vm: AppViewModel,
    current: String,
    onNavigate: (String) -> Unit,
    onOpenBookmark: (Bookmark) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val itemColors = NavigationDrawerItemDefaults.colors(
        selectedContainerColor = accent.copy(alpha = 0.16f),
        selectedIconColor = accent,
        selectedTextColor = accent,
        unselectedContainerColor = Color.Transparent,
    )
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.background,
        modifier = Modifier.width(310.dp),
    ) {
        Column(Modifier.fillMaxHeight()) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(R.drawable.ic_logo), contentDescription = null, modifier = Modifier.size(46.dp))
                Spacer(Modifier.width(14.dp))
                Text("Anime Owl", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))

            NavigationDrawerItem(
                label = { Text("Search") }, selected = current == "home", colors = itemColors,
                icon = { Icon(Icons.Rounded.Search, null) },
                onClick = { onNavigate("home") },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            NavigationDrawerItem(
                label = { Text("Sites") }, selected = current == "sites", colors = itemColors,
                icon = { Icon(Icons.Rounded.Language, null) },
                badge = { if (vm.visibleSites.isNotEmpty()) Text("${vm.visibleSites.size}", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = { onNavigate("sites") },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            NavigationDrawerItem(
                label = { Text("Settings") }, selected = current == "settings", colors = itemColors,
                icon = { Icon(Icons.Rounded.Settings, null) },
                onClick = { onNavigate("settings") },
                modifier = Modifier.padding(horizontal = 12.dp),
            )

            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.padding(horizontal = 28.dp, vertical = 6.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SectionTitle("Bookmarks")
                if (vm.bookmarks.isNotEmpty()) {
                    Text("${vm.bookmarks.size}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (vm.bookmarks.isEmpty()) {
                    item {
                        Text(
                            "Tap the bookmark icon on a result to keep it here.",
                            modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(vm.bookmarks, key = { it.url }) { b ->
                    BookmarkRow(vm, b, onOpen = { onOpenBookmark(b) })
                }
            }

            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            NavigationDrawerItem(
                label = { Text("About & credits") }, selected = current == "about", colors = itemColors,
                icon = { Icon(Icons.Rounded.Info, null) },
                onClick = { onNavigate("about") },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun BookmarkRow(vm: AppViewModel, b: Bookmark, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 24.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = b.thumb,
            contentDescription = null,
            imageLoader = vm.imageLoader,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 36.dp, height = 50.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(b.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(b.siteName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        IconButton(onClick = { vm.removeBookmark(b.url) }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.Close, "Remove", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
