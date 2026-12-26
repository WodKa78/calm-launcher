package app.calmtv.launcher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.*
import kotlinx.coroutines.*

@Composable internal fun Store(vm:LauncherViewModel) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            val valid=withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use {
                    val chars=CharArray(8192)
                    val count=it.read(chars)
                    count in 1 until chars.size && vm.access.importLicence(String(chars,0,count).trim())
                } }.getOrDefault(false)
            }
            if(valid) vm.updateAccess() else message="Invalid licence"
        }
    }
    when {
        vm.access.preview -> Txt("Test both editions without payment.",size=14.sp)
        BuildConfig.LICENCE_KEY.isBlank() -> Txt("Direct licence sales are not enabled.",size=14.sp)
        else -> {
            PillButton("Import signed licence",{ runCatching { picker.launch(arrayOf("*/*")) }.onFailure { message="No file picker" } })
            Txt(message,size=13.sp)
        }
    }
}
