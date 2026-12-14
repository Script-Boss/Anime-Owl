@file:OptIn(ExperimentalMaterial3Api::class)

package com.scriptboss.animeowl.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptboss.animeowl.AppViewModel
import com.scriptboss.animeowl.core.Scanner
import com.scriptboss.animeowl.core.Site

@Composable
private fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    hint: String? = null,
    uri: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = if (uri) KeyboardType.Uri else KeyboardType.Text),
            modifier = Modifier.fillMaxWidth(),
        )
        if (hint != null) Text(hint, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun EditSiteScreen(vm: AppViewModel, siteId: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val existing = vm.sites.firstOrNull { it.id == siteId }

    var website by remember { mutableStateOf(existing?.baseUrl?.substringAfter("://") ?: "") }
    var word by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var adult by remember { mutableStateOf(existing?.adult ?: false) }
    var load by remember { mutableStateOf(existing?.load ?: "auto") }
    var type by remember { mutableStateOf(existing?.type ?: "html") }
    var testWord by remember { mutableStateOf("naruto") }
    var askDelete by remember { mutableStateOf(false) }
    var searchUrl by remember { mutableStateOf(existing?.searchUrl ?: "") }
    var rowSel by remember { mutableStateOf(existing?.rowSel ?: "") }
    var titleSel by remember { mutableStateOf(existing?.titleSel ?: "") }
    var linkSel by remember { mutableStateOf(existing?.linkSel ?: "") }
    var imgSel by remember { mutableStateOf(existing?.imgSel ?: "") }

    DisposableEffect(Unit) {
        vm.resetScanMessages()
        vm.clearTest()
        onDispose { vm.cancelScan(); vm.clearTest() }
    }

    /** Builds the site from the form, or tells the person what is missing. */
    fun draft(needName: Boolean): Site? {
        val url = searchUrl.trim()
        if (needName && name.isBlank()) { Toast.makeText(ctx, "Enter a name", Toast.LENGTH_SHORT).show(); return null }
        if (!Scanner.hasPlaceholder(url)) {
            Toast.makeText(ctx, "The search address needs {q} where the title goes", Toast.LENGTH_LONG).show(); return null
        }
        if (!url.startsWith("http")) {
            Toast.makeText(ctx, "The search address must start with http:// or https://", Toast.LENGTH_LONG).show(); return null
        }
        val scheme = url.substringBefore("://")
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?').removePrefix("www.")
        if (host.isBlank()) { Toast.makeText(ctx, "That address has no website in it", Toast.LENGTH_SHORT).show(); return null }
        return Site(
            id = existing?.id ?: host,
            name = name.trim().ifBlank { host },
            baseUrl = "$scheme://${url.substringAfter("://").substringBefore('/').substringBefore('?')}",
            searchUrl = url,
            enabled = existing?.enabled ?: true,
            adult = adult,
            load = load,
            rowSel = rowSel.trim(),
            titleSel = titleSel.trim(),
            linkSel = linkSel.trim(),
            imgSel = imgSel.trim(),
            type = type,
        )
    }

    fun save() {
        val site = draft(needName = true) ?: return
        vm.saveSite(site, existing?.id)
        onClose()
    }

    val labels = when (type) {
        "json" -> listOf("Result list path", "Title field", "Link field or template", "Image field")
        "rss" -> listOf("Item selector", "Title selector", "Link selector", "Image selector")
        else -> listOf("Result row (CSS selector)", "Title selector", "Link selector", "Image selector")
    }
    val fieldHint = when (type) {
        "json" -> "Dotted paths such as data.results. The link can be a template like /watch/{slug}. Leave all four empty to detect automatically."
        "rss" -> "Leave empty to use the feed's items. Add @attr to read an attribute."
        else -> "Leave all four empty to detect results automatically."
    }

    if (askDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Delete ${existing.name}?") },
            text = { Text("This site is removed from your list.") },
            confirmButton = {
                TextButton(onClick = { askDelete = false; vm.removeSite(existing.id); onClose() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Add site" else "Edit site", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close") } },
                actions = { IconButton(onClick = { save() }) { Icon(Icons.Rounded.Check, "Save") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        Column(
            Modifier.padding(inner).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle("Quick setup", Modifier.padding(start = 6.dp))
            SettingsCard {
                Field("Site website", website, { website = it }, placeholder = "example.com", uri = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = word,
                        onValueChange = { word = it },
                        placeholder = { Text("Search word (optional)", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            vm.scan(website, word) { s ->
                                name = s.name
                                searchUrl = s.searchUrl
                                load = s.load
                                type = "html"
                                if (website.isBlank()) website = s.baseUrl.substringAfter("://")
                            }
                        },
                        enabled = website.isNotBlank() && !vm.scanning,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(56.dp),
                    ) {
                        if (vm.scanning) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text("Scan", fontWeight = FontWeight.Bold)
                    }
                }
                val status = vm.scanError ?: vm.scanStatus
                Text(
                    status ?: "Paste the site's website and tap Scan. The app finds how its search works and fills everything below.",
                    fontSize = 13.sp,
                    color = if (vm.scanError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(4.dp))
            SectionTitle("Site", Modifier.padding(start = 6.dp))
            SettingsCard {
                Field("Name", name, { name = it })
                ToggleRow("18+ site", "Hidden unless \"Show 18+ sites\" is on", adult) { adult = it }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Type", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    ChoiceRow(
                        listOf("html" to "HTML", "json" to "JSON", "rss" to "RSS", "browser" to "Browser"),
                        type,
                    ) { type = it; if (it == "browser") load = "browser" }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("How to load", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    val shown = if (type == "browser") "browser" else load
                    ChoiceRow(
                        listOf("auto" to "Auto", "direct" to "Direct", "browser" to "In-app browser"),
                        shown,
                    ) { load = it; if (type == "browser") type = "html" }
                    Text(
                        when (shown) {
                            "direct" -> "Direct: plain request. Fast, but cannot read sites that draw results with scripts."
                            "browser" -> "In-app browser: loads the page like a browser so scripts run. Slower, works on most sites."
                            else -> "Auto: direct first, switches to the in-app browser if the site blocks apps or shows nothing."
                        },
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Field(
                    "Search URL", searchUrl, { searchUrl = it },
                    placeholder = "https://example.com/search?keyword={q+}", uri = true,
                    hint = "{q} = search text, {q-} = words-with-dashes, {q+} = words+with+plus",
                )
                Field(labels[0], rowSel, { rowSel = it }, placeholder = "optional", hint = fieldHint)
                Field(labels[1], titleSel, { titleSel = it }, placeholder = "optional")
                Field(labels[2], linkSel, { linkSel = it }, placeholder = "optional")
                Field(labels[3], imgSel, { imgSel = it }, placeholder = "optional")
            }

            Spacer(Modifier.height(4.dp))
            SectionTitle("Test", Modifier.padding(start = 6.dp))
            SettingsCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = testWord,
                        onValueChange = { testWord = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { draft(needName = false)?.let { vm.test(it, testWord.ifBlank { "naruto" }) } },
                        enabled = !vm.testing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(56.dp),
                    ) {
                        if (vm.testing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        else Text("Test", fontWeight = FontWeight.Bold)
                    }
                }
                val t = vm.testResult
                when {
                    vm.testing -> Text("Testing with the settings above…", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    t == null -> Text(
                        "Runs one search with the values above, without saving.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    t.error != null -> Text(t.error, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                    else -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${t.count} result${if (t.count == 1) "" else "s"} in ${"%.1f".format(t.ms / 1000.0)} s",
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
                        )
                        t.titles.forEach { Text(it, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }

            if (existing != null) {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = { askDelete = true },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Text("Delete site", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
