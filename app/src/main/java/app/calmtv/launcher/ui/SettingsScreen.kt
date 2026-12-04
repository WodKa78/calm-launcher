package app.calmtv.launcher.ui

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.UiState
import app.calmtv.launcher.data.CardSize
import app.calmtv.launcher.data.ThemeId
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(ui: UiState, vm: LauncherViewModel) {
    val p = LocalPalette.current
    val s = ui.settings
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { first.requestFocus() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(p.bg),
        contentPadding = PaddingValues(start = SideMargin, end = SideMargin, top = TopMargin, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("Appearance", size = 24.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                PillButton("Row diagnostics", onClick = { vm.openDiagnostics() })
                Spacer(Modifier.width(10.dp))
                PillButton("Android settings", onClick = { vm.openAndroidSettings() }, icon = { GearIcon(it, 15.dp) })
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Theme")
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ThemeId.entries.forEachIndexed { i, t ->
                        ThemeCard(
                            theme = t,
                            selected = s.theme == t,
                            onClick = { vm.setTheme(t) },
                            modifier = Modifier.weight(1f),
                            focusRequester = if (i == 0) first else null,
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionLabel("Accent")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AccentChoices.forEachIndexed { i, (name, color) ->
                        val swatch = color ?: palette(s.theme, 0).accent
                        FocusCard(
                            onClick = { vm.setAccent(i) },
                            modifier = Modifier.size(34.dp),
                            shape = CircleShape,
                            background = swatch,
                            focusScale = 1.15f,
                        ) { _ ->
                            if (s.accent == i) {
                                Box(
                                    Modifier.align(Alignment.Center).size(10.dp).clip(CircleShape)
                                        .background(if (swatch.luminance() > 0.4f) Color(0xFF10181C) else Color.White),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Txt(AccentChoices.getOrNull(s.accent)?.first ?: "", size = 12.sp, color = p.muted)
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingRow("Clock", listOf("12-hour", "24-hour"), if (s.clock24) 1 else 0) { vm.setClock24(it == 1) }
                SettingRow("Card size", CardSize.entries.map { it.label }, s.cardSize.ordinal) {
                    vm.setCardSize(CardSize.entries[it])
                }
                SettingRow("Animations", listOf("Off", "Subtle"), if (s.animations) 1 else 0) { vm.setAnimations(it == 1) }
                SettingRow(
                    "Open YouTube videos in",
                    listOf("YouTube", "TizenTube"),
                    if (s.openInTizenTube) 1 else 0,
                    note = if (!ui.tizenTubeInstalled) "TizenTube is not installed, so YouTube is used." else null,
                ) { vm.setOpenInTizenTube(it == 1) }
            }
        }
    }
}

@Composable
private fun ThemeCard(
    theme: ThemeId,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    focusRequester: FocusRequester?,
) {
    val p = LocalPalette.current
    val t = palette(theme, 0)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FocusCard(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().height(96.dp),
            shape = RoundedCornerShape(12.dp),
            background = t.bg,
            focusRequester = focusRequester,
            focusScale = 1.05f,
        ) { _ ->
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(28.dp, 6.dp).clip(RoundedCornerShape(3.dp)).background(t.text))
                Row(Modifier.fillMaxWidth().height(32.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(t.surface2))
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(t.surface2))
                    Box(Modifier.weight(0.8f).fillMaxSize().clip(RoundedCornerShape(5.dp)).background(t.surface))
                }
                Row(Modifier.fillMaxWidth().height(18.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(4) { idx ->
                        Box(
                            Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(3.dp))
                                .background(if (idx == 0) t.accent else t.surface),
                        )
                    }
                }
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(12.dp).clip(CircleShape).background(t.accent),
                )
            }
        }
        Txt(theme.label, size = 14.sp, weight = FontWeight.SemiBold)
        Txt(theme.description, size = 11.sp, color = p.muted)
    }
}

@Composable
private fun SettingRow(
    label: String,
    options: List<String>,
    selected: Int,
    note: String? = null,
    onSelect: (Int) -> Unit,
) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(p.surface)
            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).widthIn(min = 120.dp)) {
            Txt(label, size = 14.sp, weight = FontWeight.Medium)
            if (note != null) Txt(note, size = 11.sp, color = p.muted)
        }
        Segmented(options, selected, onSelect)
    }
}
