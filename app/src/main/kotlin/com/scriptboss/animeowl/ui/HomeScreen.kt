@file:OptIn(ExperimentalMaterial3Api::class)

package com.scriptboss.animeowl.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.scriptboss.animeowl.AppViewModel
import com.scriptboss.animeowl.core.Hit

@Composable
fun HomeScreen(vm: AppViewModel, onMenu: () -> Unit, onOpenSites: () -> Unit) {
    val ctx = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Anime Owl", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onMenu) { Icon(Icons.Rounded.Menu, "Menu") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            SearchCard(vm)

            vm.message?.let {
                Text(
                    it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }

            if (vm.visibleSites.isEmpty()) {
                EmptyState(
                    title = "No sites yet",
                    body = "Add the anime sites you want to search, just by their domain.",
                    action = "Add a site",
                    onAction = onOpenSites,
                )
            } else if (!vm.hasSearched) {
                EmptyState(
                    title = "Search ${vm.activeSites.size} site${if (vm.activeSites.size == 1) "" else "s"} at once",
                    body = "Name only finds every season and episode. Add a season, or season and episode, to narrow it down.",
                )
            } else {
                ResultsArea(vm)
            }
        }
    }
}

@Composable
private fun SearchCard(vm: AppViewModel) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val go = {
        keyboard?.hide()
        focus.clearFocus()
        vm.search()
    }
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = vm.name,
                onValueChange = { vm.name = it },
                label = { Text("Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { go() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = vm.season,
                    onValueChange = { vm.season = it.filter(Char::isDigit).take(3) },
                    label = { Text("Season") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { go() }),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = vm.episode,
                    onValueChange = { vm.episode = it.filter(Char::isDigit).take(4) },
                    label = { Text("Episode") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { go() }),
                    modifier = Modifier.weight(1f),
                )
            }
            Button(
                onClick = { go() },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Search", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ResultsArea(vm: AppViewModel) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val shown = remember(vm.results, vm.filterSite) { vm.results.filter { vm.filterSite == null || it.siteId == vm.filterSite } }
    val active = vm.visibleSites.filter { vm.statuses.containsKey(it.id) }

    if (vm.searching) {
        val done = vm.statuses.values.count { !it.loading }
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        Text(
            "Searching… $done of ${vm.statuses.size} sites",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = vm.filterSite == null,
                onClick = { vm.filterSite = null },
                label = { Text("All (${vm.results.size})") },
            )
        }
        items(active, key = { it.id }) { s ->
            val st = vm.statuses[s.id]
            FilterChip(
                selected = vm.filterSite == s.id,
                onClick = { vm.filterSite = if (vm.filterSite == s.id) null else s.id },
                label = { Text("${s.name} (${st?.count ?: 0})") },
                leadingIcon = {
                    when {
                        st?.loading == true -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                        st?.error != null -> Icon(Icons.Rounded.Warning, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                        else -> {}
                    }
                },
            )
        }
    }

    active.filter { vm.statuses[it.id]?.error != null && (vm.filterSite == null || vm.filterSite == it.id) }.forEach {
        Text(
            "${it.name}: ${vm.statuses[it.id]?.error}",
            color = MaterialTheme.colorScheme.error, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 1.dp),
        )
    }

    if (!vm.searching && shown.isEmpty()) {
        EmptyState(
            title = "Nothing found",
            body = "Try a shorter name, or fewer boxes. Sites that failed are marked with a warning.",
        )
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(shown, key = { it.siteId + it.url }) { h ->
            HitCard(
                modifier = Modifier.animateItem(),
                vm = vm,
                h = h,
                onOpen = { openLink(ctx, h.url) },
                onCopy = {
                    clipboard.setText(AnnotatedString(h.url))
                    Toast.makeText(ctx, "Link copied", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}

@Composable
private fun HitCard(modifier: Modifier, vm: AppViewModel, h: Hit, onOpen: () -> Unit, onCopy: () -> Unit) {
    val saved = vm.isBookmarked(h.url)
    Card(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 62.dp, height = 86.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Movie, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                AsyncImage(
                    model = h.thumb,
                    contentDescription = null,
                    imageLoader = vm.imageLoader,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(h.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(h.siteName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    h.season?.let { Tag("Season $it") }
                    if (h.episode != null) Tag("Episode ${h.episode}") else Tag("Series")
                }
            }
            Column {
                IconButton(onClick = { vm.toggleBookmark(h) }, modifier = Modifier.size(40.dp)) {
                    Icon(
                        if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        "Bookmark",
                        tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.ContentCopy, "Copy link", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun EmptyState(title: String, body: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(body, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(6.dp))
            Button(onClick = onAction, shape = RoundedCornerShape(14.dp)) { Text(action) }
        }
    }
}
