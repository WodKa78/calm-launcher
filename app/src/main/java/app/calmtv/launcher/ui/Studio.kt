package app.calmtv.launcher.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.*
import app.calmtv.launcher.data.*
import kotlinx.coroutines.*

internal val LocalPersonal = staticCompositionLocalOf { Personal() }

private val looks = mapOf(
    "Nordic" to "364550,92A598,ECEADC", "Cinema" to "100C12,891C35,F3CD83",
    "Tokyo" to "191449,E61F96,91CEFF", "Midnight" to "000000,191925,B0BBCF",
    "Mediterranean" to "24506B,DC704A,FFE4B6", "Aurora" to "503BBA,07DBB6,80FFCB",
    "Sunset" to "FF7012,F0167A,FFCB94", "Mono" to "131313,969696,E5E5E5"
)

@Composable
internal fun Studio(ui: UiState, vm: LauncherViewModel, prompt: TextPrompt, profiles: Boolean) {
    val s = ui.settings
    val p = s.personal
    val ctx = LocalContext.current
    val first = remember { FocusRequester() }
    val folder = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(if (profiles) "Profiles" else "Studio") }
    fun toast(msg: String) = Toast.makeText(ctx,msg,Toast.LENGTH_LONG).show()
    fun ask(label: String, value: String, save: (String) -> Unit) =
        prompt(label,value,TextKind.TEXT) { save(it.trim().take(500)) }
    fun select(name: String) {
        if (vm.locked(name)) prompt("PIN for $name","",TextKind.PASSWORD) {
            if (!vm.select(name,it)) toast("Incorrect PIN or temporarily locked")
        } else if (!vm.select(name,"")) toast("Choose a name of 1–30 characters")
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        val photos = files.take(100).mapNotNull { uri ->
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                uri.toString()
            }.getOrNull()
        }
        if (photos.isNotEmpty()) vm.personal { it.copy(photos = photos) } else if (files.isNotEmpty()) toast("No persistent photo access")
    }
    var iconPkg by remember { mutableStateOf("") }
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && iconPkg.isNotBlank()) runCatching {
            ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
            vm.personal { it.copy(icons = it.icons + (iconPkg to uri.toString())) }
        }.onFailure { toast("Cannot use this image") }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            val images = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx,uri)?.listFiles().orEmpty()
                        .filter { it.type?.startsWith("image/") == true }.take(150).map { it.uri.toString() }
                }.getOrDefault(emptyList())
            }
            if (images.isEmpty()) toast("No readable images") else vm.personal { it.copy(photos = images) }
        }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            vm.backupFolder(uri.toString())
            toast("Daily backup enabled")
        }.onFailure { toast("Folder must allow writing") }
    }
    fun pick(action: () -> Unit) { runCatching(action).onFailure { toast("A system file picker is required") } }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(section,ui.pro) { list.scrollToItem(0); delay(65); runCatching { first.requestFocus() } }
    androidx.activity.compose.BackHandler(!profiles && section != "Studio") { section = "Studio" }
    LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = SideMargin,vertical = TopMargin),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Txt(if (vm.access.preview && section == "Studio") "Calm Lab" else section, size = 24.sp, weight = FontWeight.SemiBold)
                Txt(if (!ui.pro) "Free" else if (vm.access.preview) "Premium preview" else "Premium", size = 13.sp)
                Spacer(Modifier.weight(1f))
                PillButton(if (section == "Studio" || profiles) "Done" else "Back", {
                    if (section == "Studio" || profiles) vm.goHome() else section = "Studio"
                },modifier = Modifier.focusProperties {
                    if (ui.pro && section == "Ambient+") down = folder
                },focusRequester = first)
            }
        }
        if (section == "Studio" && vm.access.preview && s.profile == "Home") item {
            Choice("Test edition", listOf("Free","Premium"),if (ui.pro) 1 else 0) { vm.testAccess(it == 1) }
        }
        if (!ui.pro) {
            item {
                Txt("Premium adds personal profiles, photo slideshows, Theme Studio, smart rows and phone setup.",
                    size = 16.sp, maxLines = 4)
                PurchasePanel(vm)
            }
        } else when (section) {
            "Studio" -> {
                if (BuildConfig.CHANNEL == "play") item { PurchasePanel(vm) }
                listOf("Profiles","Theme Studio","Ambient+","Filters","Media hub","Apps","Phone setup","Backups").chunked(2).forEach { group ->
                    item { Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        group.forEach { name ->
                            FocusCard({ section = name },Modifier.weight(1f).height(64.dp)) {
                                Txt(name,Modifier.align(Alignment.CenterStart).padding(start=18.dp),size=17.sp)
                            }
                        }
                    } }
                }
            }
            "Profiles" -> {
                item { Txt("Active · ${s.profile}     Guest changes expire on exit. PINs protect profile switching only.",size=13.sp) }
                item { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    PillButton("New profile", { ask("Profile name","") { if (it !in vm.profiles()) select(it) else toast("Name in use") } })
                    if (s.profile != "Guest") PillButton("Change PIN", {
                        fun change() = prompt("4–8 digits or blank to remove","",TextKind.PASSWORD) { pin ->
                            runCatching { vm.lock(pin) }.onSuccess { toast("PIN updated") }.onFailure { toast("Use 4–8 digits") }
                        }
                        if (vm.locked(s.profile)) prompt("Current PIN","",TextKind.PASSWORD) { pin ->
                            if (vm.checkPin(pin)) change() else toast("Incorrect PIN")
                        } else change()
                    })
                } }
                if (s.profile != "Guest") item {
                    Switch("Simple Home · favourites only",p.simple) { v -> vm.personal { it.copy(simple=v) } }
                }
                vm.profiles().forEach { name -> item { PillButton(name + if (vm.locked(name)) " · PIN" else "",
                    { if (s.profile != name) select(name) },selected = name == s.profile) } }
            }
            "Filters" -> {
                item { PillButton("Block keywords · " + p.keywords.ifBlank { "None" }, {
                    ask("Comma-separated words or phrases",p.keywords) { v -> vm.personal { it.copy(keywords=v) } }
                }) }
                item { PillButton("Priority channels · " + p.priority.ifBlank { "None" }, {
                    ask("Comma-separated channel names",p.priority) { v -> vm.personal { it.copy(priority=v) } }
                }) }
                item { Choice("Minimum minutes",listOf("Off","2","5","10","20"),listOf(0,2,5,10,20).indexOf(p.minimum)) { i ->
                    vm.personal { it.copy(minimum=listOf(0,2,5,10,20)[i]) }
                } }
                item { Choice("Shorts cutoff",listOf("Tag","61s","90s","180s"),listOf(0,61,90,180).indexOf(p.shortSeconds)) { i ->
                    vm.personal { it.copy(shortSeconds=listOf(0,61,90,180)[i]) }
                } }
                item { Choice("Age where supplied",listOf("Any","Day","Week","Month"),listOf(0,1,7,30).indexOf(p.maxDays)) { i ->
                    vm.personal { it.copy(maxDays=listOf(0,1,7,30)[i]) }
                } }
                item { Switch("Skip live streams",p.skipLive) { v -> vm.personal { it.copy(skipLive=v) } } }
                item { Switch("Remove duplicates",p.dedupe) { v -> vm.personal { it.copy(dedupe=v) } } }
                item { PillButton("Clear temporary channel mutes", { vm.personal { it.copy(mute=emptyMap()) } }) }
            }
            "Media hub" -> {
                item { Switch("Smart rows from available videos",p.smart) { v -> vm.personal { it.copy(smart=v) } } }
                item { PillButton("Custom row · " + p.customRow.ifBlank { "Off" }, {
                    ask("Match title or channel, separated by commas",p.customRow) { v -> vm.personal { it.copy(customRow=v) } }
                }) }
                item { MediaSetup(vm,prompt) }
            }
            "Theme Studio" -> {
                val themes = looks + p.presets
                themes.keys.chunked(4).forEach { group -> item {
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        group.forEach { name -> PillButton(name, {
                            val values = themes.getValue(name).split(",")
                            if (values.size == 3 && values.all { it.matches(Regex("[0-9A-Fa-f]{6}")) })
                                vm.personal { it.copy(start=values[0],end=values[1],tint=values[2]) }
                        }) }
                    }
                } }
                item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    PillButton("Custom colours", {
                        ask("Start, end, accent · six hex digits each",listOf(p.start,p.end,p.tint).joinToString(",")) { raw ->
                            val v=raw.replace("#","").split(",").map { it.trim() }
                            if (v.size==3 && v.all { it.matches(Regex("[0-9a-fA-F]{6}")) })
                                vm.personal { it.copy(start=v[0],end=v[1],tint=v[2]) } else toast("Enter three hex colours")
                        }
                    })
                    PillButton("Save look", { ask("Name","") { n -> if(n.isNotBlank() && p.start.isNotBlank())
                        vm.personal { it.copy(presets=it.presets + (n to listOf(p.start,p.end,p.tint).joinToString(","))) } } })
                    PillButton("Use scheduled themes", { vm.personal { it.copy(start="",end="",tint="") } })
                } }
                if (p.photos.isNotEmpty()) item {
                    PillButton("Match first Ambient photo", { scope.launch {
                        val colors = withContext(Dispatchers.IO) {
                            runCatching {
                                val request = coil.request.ImageRequest.Builder(ctx).data(Uri.parse(p.photos.first()))
                                    .size(96,96).allowHardware(false).build()
                                val image = coil.Coil.imageLoader(ctx).execute(request).drawable as android.graphics.drawable.BitmapDrawable
                                val swatches = androidx.palette.graphics.Palette.from(image.bitmap).generate()
                                val main = swatches.getDominantColor(0xFF364550.toInt())
                                val bright = swatches.getVibrantColor(swatches.getMutedColor(0xFF92A598.toInt()))
                                val accent = swatches.getLightVibrantColor(0xFFECEADC.toInt())
                                listOf(main,bright,accent).map { "%06X".format(it and 0xffffff) }
                            }.getOrNull()
                        }
                        if (colors == null) toast("Could not read photo")
                        else if (vm.ui.value.settings.profile == s.profile)
                            vm.personal { it.copy(start=colors[0],end=colors[1],tint=colors[2]) }
                    } })
                }
                item { Choice("Gradient",listOf("Soft","Across","Down","Diagonal"),p.direction) { i ->
                    vm.personal { it.copy(direction=i) }
                } }
                item { Choice("Media card size",listOf("80%","100%","120%"),listOf(80,100,120).indexOf(p.scale)) { i ->
                    vm.personal { it.copy(scale=listOf(80,100,120)[i]) }
                } }
                item { Choice("Corner radius",listOf("Square","Soft","Round"),listOf(0,10,20).indexOf(p.radius)) { i ->
                    vm.personal { it.copy(radius=listOf(0,10,20)[i]) }
                } }
                item { Choice("Card spacing",listOf("Tight","Normal","Wide"),listOf(10,16,24).indexOf(p.spacing)) { i ->
                    vm.personal { it.copy(spacing=listOf(10,16,24)[i]) }
                } }
                item { Choice("Typeface",listOf("Sans","Serif","Mono"),p.style) { i -> vm.personal { it.copy(style=i) } } }
            }
            "Ambient+" -> {
                item { Txt("Choose local photos or a NAS folder exposed by the Android document picker.",size=13.sp) }
                item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    PillButton("Folder",{ pick { folderPicker.launch(null) } },
                        modifier=Modifier.focusProperties { up = first },focusRequester=folder)
                    PillButton("Photos · " + p.photos.size,{ pick { picker.launch(arrayOf("image/*")) } })
                    PillButton("Clear",{ vm.personal { it.copy(photos=emptyList(),wallpaper=false) } })
                    PillButton("Preview",{ (ctx as? MainActivity)?.activateAmbient() })
                } }
                item { Switch("First photo as wallpaper",p.wallpaper) { v -> vm.personal { it.copy(wallpaper=v) } } }
                item { Choice("Clock",listOf("Classic","Large","Analogue","Minimal"),p.clock) { i -> vm.personal { it.copy(clock=i) } } }
                item { Choice("Photo interval",listOf("10s","30s","1m","5m"),listOf(10,30,60,300).indexOf(p.interval)) { i ->
                    vm.personal { it.copy(interval=listOf(10,30,60,300)[i]) }
                } }
                item { Switch("Photo transitions",p.fade) { v -> vm.personal { it.copy(fade=v) } } }
                item { Choice("Image dimming",listOf("25%","50%","75%"),listOf(25,50,75).indexOf(p.dim)) { i ->
                    vm.personal { it.copy(dim=listOf(25,50,75)[i]) }
                } }
                item { PillButton("Weather and sunrise · " + p.weather.ifBlank { "Off" },{
                    ask("Open-Meteo · latitude,longitude or blank to disable",p.weather) { v -> vm.personal { it.copy(weather=v) } }
                }) }
                item { Switch("Switch themes at sunrise and sunset",p.solar) { v -> vm.personal { it.copy(solar=v) } } }
                item { PillButton("Personal message", { ask("Home and clock message",p.widget) { v -> vm.personal { it.copy(widget=v) } } }) }
            }
            "Phone setup" -> item { PhoneSetup(vm,ui) }
            "Backups" -> {
                item { Txt(ui.backupStatus.ifBlank { "Backup folder · choose or replace" },size=13.sp) }
                item { Txt("Daily settings snapshots while Calm is running. Use a writable local or NAS folder. No login details or history.",size=14.sp,maxLines=3) }
                item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    PillButton("Choose backup folder",{ pick { backupPicker.launch(null) } })
                    PillButton("Stop",{ vm.backupFolder("") })
                } }
            }
            "Apps" -> {
                item { Txt("Group apps on Home. Choose an app and enter a group name, or leave it blank to clear.",size=12.sp) }
                ui.orderedApps.forEach { app -> item(key=app.pkg) {
                    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        PillButton(app.label + " · " + (p.folders[app.pkg] ?: "No group"), {
                            ask("Group or blank to remove",p.folders[app.pkg].orEmpty()) { v -> vm.personal {
                                it.copy(folders=if(v.isEmpty()) it.folders-app.pkg else it.folders+(app.pkg to v)) } }
                        })
                        PillButton("Image",{ iconPkg=app.pkg; pick { iconPicker.launch(arrayOf("image/*")) } })
                        if(app.pkg in p.icons) PillButton("Reset image",{ vm.personal { it.copy(icons=it.icons-app.pkg) } })
                    }
                } }
            }
        }
    }
}

@Composable private fun Switch(label:String, enabled:Boolean, action:(Boolean)->Unit) =
    Choice(label,listOf("Off","On"),if(enabled) 1 else 0) { action(it==1) }

@Composable private fun Choice(label:String, choices:List<String>, current:Int, action:(Int)->Unit) {
    Row(Modifier.fillMaxWidth().background(LocalPalette.current.surface,RoundedCornerShape(12.dp)).padding(10.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Txt(label,Modifier.weight(1f),size=14.sp)
        Segmented(choices,current,action)
    }
}

@Composable private fun MediaSetup(vm: LauncherViewModel,prompt:TextPrompt) {
    val ui by vm.ui.collectAsState()
    val ctx=LocalContext.current
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SectionLabel("Connected libraries")
        Txt("Use an HTTPS server and a personal read-only token. Cards open the service’s item page.",size=13.sp,maxLines=2)
        if (ui.settings.profile=="Guest") Txt("Sign in from a saved profile.",size=13.sp)
        else sources.forEach { src ->
            val name=src.name
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically) {
                PillButton("Connect $name",{
                    fun finish(host:String,id:String) = prompt("$name access token","",TextKind.PASSWORD) { token ->
                        if (token.isNotBlank()) runCatching { vm.connect(name,host,id,token.trim()) }
                            .onFailure { Toast.makeText(ctx,"Check the server address",Toast.LENGTH_LONG).show() }
                    }
                    if(name=="Trakt") prompt("Trakt client ID","",TextKind.TEXT) { finish("",it.trim()) }
                    else prompt("HTTPS base URL","https://",TextKind.TEXT) { host ->
                        if(name=="Plex") finish(host,"")
                        else prompt("User ID","",TextKind.TEXT) { id -> finish(host.trim(),id.trim()) }
                    }
                })
                if(vm.configured(name)) {
                    PillButton("Disconnect",{vm.connect(name,"","","")})
                    Txt(ui.sourceStatus[name] ?: "Checking…",size=12.sp)
                }
            }
        }
    }
}
