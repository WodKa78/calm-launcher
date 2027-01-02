package app.calmtv.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.Area
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.Overlay
import app.calmtv.launcher.UiState
import app.calmtv.launcher.data.Program
import kotlinx.coroutines.delay

/**
 * Search: type or speak a word (the text dialog takes voice input on the remote), and get the
 * matching apps plus the videos currently on the home-screen rows. OK opens the app or plays the
 * video; Back returns to the home screen.
 */
@Composable
fun SearchScreen(ui: UiState, vm: LauncherViewModel, promptText: TextPrompt) {
    val p = LocalPalette.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(60); runCatching { first.requestFocus() } }
    val q = ui.searchQuery
    val results = ui.searchApps.size + ui.searchVideos.size

    Column(Modifier.fillMaxSize().padding(top = TopMargin)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SideMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("Search", size = 24.sp, weight = FontWeight.SemiBold)
            Spacer(Modifier.width(12.dp))
            PillButton(
                if (q.isBlank()) "Type or speak a search" else "“${q}” · search again",
                onClick = { promptText("Search apps and videos", q, TextKind.TEXT) { vm.search(it) } },
                selected = true,
                focusRequester = first,
            )
            Spacer(Modifier.weight(1f))
            if (q.isNotBlank()) Txt("${results} found", size = 13.sp, color = p.muted)
        }
        Txt(
            if (q.isBlank()) "Matches app names and the titles and channels of the videos on your rows."
            else "OK opens an app or plays a video from your rows. Back returns to the home screen.",
            Modifier.padding(horizontal = SideMargin, vertical = 6.dp),
            size = 12.sp,
            color = p.muted,
        )
        if (q.isBlank() || results == 0) {
            if (q.isNotBlank()) Txt("Nothing found for “${q}”.", Modifier.padding(horizontal = SideMargin, vertical = 12.dp), size = 13.sp, color = p.muted)
            Box(Modifier.weight(1f))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = SideMargin, end = SideMargin, top = 8.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (ui.searchApps.isNotEmpty()) {
                    item(key = "apps") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SectionLabel("Apps · ${ui.searchApps.size}")
                            LazyRow(
                                contentPadding = PaddingValues(vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                items(ui.searchApps, key = { it.pkg }) { app ->
                                    AppBannerTile(
                                        app = app,
                                        modifier = Modifier.width(170.dp),
                                        onClick = { vm.launchApp(app.pkg) },
                                        onLongClick = { vm.openOverlay(Overlay.AppMenu(app.pkg, Area.APPS)) },
                                        focusRequester = null,
                                    )
                                }
                            }
                        }
                    }
                }
                if (ui.searchVideos.isNotEmpty()) {
                    item(key = "videos") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SectionLabel("Videos on your rows · ${ui.searchVideos.size}")
                            LazyRow(
                                contentPadding = PaddingValues(vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                itemsIndexed(ui.searchVideos, key = { i, _ -> "video-$i" }) { _, video ->
                                    VideoCard(video) { vm.openProgram(video) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoCard(p: Program, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Column(Modifier.width(220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FocusCard(
            onClick = onClick,
            modifier = Modifier.size(220.dp, 124.dp),
            shape = RoundedCornerShape(10.dp),
            background = pal.surface2,
        ) { _ ->
            coil.compose.AsyncImage(
                model = p.imageUri,
                contentDescription = p.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Txt(p.title, size = 12.sp, weight = FontWeight.Medium)
        p.channel?.let { Txt(it, size = 11.sp, color = pal.muted) }
    }
}
