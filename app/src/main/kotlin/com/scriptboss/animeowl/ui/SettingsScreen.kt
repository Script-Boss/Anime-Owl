@file:OptIn(ExperimentalMaterial3Api::class)

package com.scriptboss.animeowl.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptboss.animeowl.AppViewModel

@Composable
fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
fun ToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** A row of outlined buttons; the chosen one gets the accent outline. */
@Composable
fun ChoiceRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val lit = lerp(accent, MaterialTheme.colorScheme.onSurface, 0.3f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(
                Modifier
                    .weight(label.length.coerceAtLeast(4) + 6f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (on) accent.copy(alpha = 0.22f) else Color.Transparent)
                    .border(
                        BorderStroke(if (on) 2.dp else 1.dp, if (on) accent else MaterialTheme.colorScheme.outline),
                        RoundedCornerShape(14.dp),
                    )
                    .clickable { onSelect(key) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center,
                    maxLines = 1, softWrap = false,
                    color = if (on) lit else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, onMenu: () -> Unit) {
    val ctx = LocalContext.current
    var sortMenu by remember { mutableStateOf(false) }
    val sortLabel = if (vm.sort == "az") "A–Z" else "Best match"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onMenu) { Icon(Icons.Rounded.Menu, "Menu") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        Column(
            Modifier.padding(inner).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionTitle("Appearance", Modifier.padding(start = 6.dp))
            SettingsCard {
                ToggleRow("AMOLED black", "Pure black background in dark theme", vm.amoled, vm::updateAmoled)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Accent color", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        accents.forEachIndexed { i, c ->
                            val picked = vm.accent == i
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .then(
                                        if (picked) Modifier.border(BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground), CircleShape)
                                        else Modifier
                                    )
                                    .clickable { vm.updateAccent(i) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (picked) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color.White)
                            }
                        }
                    }
                }
            }

            Text("Theme", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
            ChoiceRow(
                listOf("light" to "Light", "dark" to "Dark", "system" to "System"),
                vm.theme, vm::updateTheme,
            )

            Spacer(Modifier.height(6.dp))
            SectionTitle("Search", Modifier.padding(start = 6.dp))
            SettingsCard {
                ToggleRow("Show 18+ sites", "Search and list 18+ sites. Off by default.", vm.show18, vm::updateShow18)
                Row(
                    Modifier.fillMaxWidth().clickable { sortMenu = true }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Default sort", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Box {
                        Text(sortLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            DropdownMenuItem(text = { Text("Best match") }, onClick = { vm.updateSort("best"); sortMenu = false })
                            DropdownMenuItem(text = { Text("A–Z") }, onClick = { vm.updateSort("az"); sortMenu = false })
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text("Time limit per site", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("Give up on a slow site after this long", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ChoiceRow(
                        listOf("15" to "15 s", "30" to "30 s", "45" to "45 s", "60" to "60 s"),
                        vm.timeLimit.toString(),
                    ) { vm.updateTimeLimit(it.toInt()) }
                }
            }

            Spacer(Modifier.height(6.dp))
            SectionTitle("In-app browser", Modifier.padding(start = 6.dp))
            SettingsCard {
                ToggleRow(
                    "Use for blocked sites",
                    "Sites that need scripts or show bot checks open in a hidden browser",
                    vm.useBrowser, vm::updateUseBrowser,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().clickable {
                        vm.clearBrowserData()
                        Toast.makeText(ctx, "Browser data cleared", Toast.LENGTH_SHORT).show()
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Clear browser data", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("Sites will ask for the bot check again", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(6.dp))
            SectionTitle("Sites", Modifier.padding(start = 6.dp))
            SettingsCard {
                Row(
                    Modifier.fillMaxWidth().clickable {
                        val n = vm.addMissingDefaults()
                        Toast.makeText(ctx, if (n == 0) "No default sites are missing" else "Added $n site${if (n == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Add missing default sites", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("Brings back default sites you deleted", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().clickable {
                        vm.resetSites()
                        Toast.makeText(ctx, "Sites reset to defaults", Toast.LENGTH_SHORT).show()
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Reset all sites to defaults", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.error)
                        Text("Removes the sites you added or edited", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
