package app.calmtv.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.Area
import app.calmtv.launcher.LauncherViewModel
import app.calmtv.launcher.data.AppInfo
import app.calmtv.launcher.Overlay
import app.calmtv.launcher.UiState
import kotlinx.coroutines.delay

@Composable
fun AllAppsScreen(ui: UiState, vm: LauncherViewModel) {
    val p = LocalPalette.current
    val first = remember { FocusRequester() }
    val apps = ui.apps.filter { ui.showHidden || it.pkg !in ui.settings.hidden }
    val hiddenCount = ui.apps.count { it.pkg in ui.settings.hidden }

    LaunchedEffect(ui.overlay == null, apps.isNotEmpty()) {
        if (ui.overlay == null) {
            delay(60)
            runCatching { first.requestFocus() }
        }
    }

    Column(Modifier.fillMaxSize().padding(top = TopMargin)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = SideMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt("All apps", size = 24.sp, weight = FontWeight.SemiBold)
            Spacer(Modifier.width(12.dp))
            Txt(
                if (hiddenCount > 0) "A–Z · $hiddenCount hidden" else "A–Z",
                size = 13.sp,
                color = p.muted,
            )
            Spacer(Modifier.weight(1f))
            PillButton(
                if (ui.pickFavourites) "Done choosing" else "Choose favourites",
                onClick = { if (ui.pickFavourites) vm.goHome() else vm.togglePickFavourites() },
                selected = ui.pickFavourites,
            )
            Spacer(Modifier.width(10.dp))
            if (hiddenCount > 0) {
                PillButton(
                    if (ui.showHidden) "Hide hidden apps" else "Show hidden apps",
                    onClick = { vm.toggleShowHidden() },
                )
            }
        }
        Txt(
            if (ui.pickFavourites) "Press OK to add or remove a favourite (★). They appear in the first row of the home screen, in the order you pick them."
            else "Hold OK on an app for options: favourite, hide, app info. Move favourites on the home screen.",
            Modifier.padding(horizontal = SideMargin, vertical = 6.dp),
            size = 12.sp,
            color = p.muted,
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(LocalDims.current.appColumns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = SideMargin, end = SideMargin, top = 16.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            itemsIndexed(apps, key = { _, a -> a.pkg }) { i, app ->
                val hidden = app.pkg in ui.settings.hidden
                AppBannerTile(
                    app = app,
                    modifier = Modifier.fillMaxWidth().alpha(if (hidden) 0.45f else 1f),
                    onClick = { if (ui.pickFavourites) vm.toggleFavourite(app.pkg) else vm.launchApp(app.pkg) },
                    favourite = app.pkg in ui.settings.favourites,
                    onLongClick = { vm.openOverlay(Overlay.AppMenu(app.pkg, Area.APPS)) },
                    focusRequester = if (i == 0) first else null,
                )
            }
        }
    }
}

/** 16:9 app tile showing the app's TV banner, or its icon and name when it has none. */
@Composable
fun AppBannerTile(
    app: AppInfo,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    focusRequester: FocusRequester?,
    moving: Boolean = false,
    favourite: Boolean = false,
) {
    val p = LocalPalette.current
    FocusCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.aspectRatio(16f / 9f),
        shape = RoundedCornerShape(10.dp),
        background = if (moving) p.accent else p.surface,
        focusRequester = focusRequester,
    ) { _ ->
        val custom=LocalPersonal.current.icons[app.pkg]
        if (custom != null && !moving) {
            coil.compose.AsyncImage(android.net.Uri.parse(custom),app.label,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        } else if (app.banner != null && !moving) {
            Image(app.banner, app.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(
                Modifier.fillMaxSize().padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                AppMark(app.label, app.icon, 30.dp)
                Txt(
                    if (moving) "◀ ${app.label} ▶" else app.label,
                    size = 11.sp,
                    weight = FontWeight.Medium,
                    color = if (moving) p.onAccent else p.text,
                )
            }
        }
        if (!moving && (custom != null || app.banner != null)) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Color.Black.copy(alpha=0.76f)).padding(horizontal=6.dp,vertical=3.dp),
                contentAlignment=Alignment.Center) {
                Txt(app.label,size=11.sp,weight=FontWeight.SemiBold,color=Color.White)
            }
        }
        if (favourite) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(5.dp).size(20.dp).clip(CircleShape).background(p.accent),
                contentAlignment = Alignment.Center,
            ) {
                Txt("★", size = 11.sp, color = p.onAccent)
            }
        }
    }
}
