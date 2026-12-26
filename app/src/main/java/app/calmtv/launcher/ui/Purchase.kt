package app.calmtv.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.LauncherViewModel

@Composable internal fun PurchasePanel(vm:LauncherViewModel) {
    Txt(if(vm.access.preview) "Use Test edition to explore Premium. No payment required."
        else "Premium sales are not yet enabled.", size=14.sp)
}
