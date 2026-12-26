package app.calmtv.launcher.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import fi.iki.elonen.NanoHTTPD
import java.net.NetworkInterface
import java.net.Inet4Address
import java.util.UUID
import kotlinx.coroutines.*
import org.json.*

private class Pairing(val address:String, val model:JSONObject, val submit:(JSONObject)->Unit):NanoHTTPD(address,0) {
    private val key=UUID.randomUUID().toString()
    private val deadline=android.os.SystemClock.elapsedRealtime()+300000
    val url get()="http://$address:$listeningPort/#$key"
    override fun serve(session:IHTTPSession):Response {
        fun response(status:Response.Status,type:String,body:String)=newFixedLengthResponse(status,type,body).apply {
            addHeader("Cache-Control","no-store")
            addHeader("X-Frame-Options","DENY")
            addHeader("Referrer-Policy","no-referrer")
            addHeader("Content-Security-Policy","default-src 'none'; connect-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'")
        }
        fun deny()=response(Response.Status.FORBIDDEN,"text/plain","Unavailable")
        if(session.headers["host"]!="$address:$listeningPort" || android.os.SystemClock.elapsedRealtime()>deadline) return deny()
        if(session.uri=="/" && session.method==Method.GET) return response(Response.Status.OK,"text/html",page)
        if(session.uri!="/config" || session.headers["x-calm"]!=key) return deny()
        if(session.method==Method.GET) return response(Response.Status.OK,"application/json",model.toString())
        if(session.method!=Method.POST || session.headers["origin"]!="http://$address:$listeningPort") return deny()
        val size=session.headers["content-length"]?.toIntOrNull() ?: return deny()
        if(size !in 1..32768 || session.headers.containsKey("transfer-encoding")) return deny()
        return runCatching {
            val bytes=ByteArray(size)
            java.io.DataInputStream(session.inputStream).readFully(bytes)
            val proposal=JSONObject(String(bytes,Charsets.UTF_8))
            require(proposal.getJSONArray("favs").length()<=500 && proposal.getJSONArray("rows").length()<=500)
            Handler(Looper.getMainLooper()).post { submit(proposal) }
            response(Response.Status.OK,"text/plain","Confirm the changes on your TV.")
        }.getOrElse { deny() }
    }
    private val page="""<!doctype html><meta name=viewport content="width=device-width,initial-scale=1"><title>Calm</title>
<style>body{background:#10191d;color:#ecf4ef;font:16px system-ui;margin:24px auto;max-width:560px;padding:0 20px}article{display:flex;align-items:center;gap:8px;margin:8px 0}span{flex:1}button,input{border:0;border-radius:12px;padding:12px;background:#24393e;color:white}input{box-sizing:border-box;width:100%}button{min-width:42px}#save{background:#94e3d2;color:#071b1a;font-weight:bold;width:100%;margin-top:24px}h2{font-size:18px;color:#94e3d2}</style>
<h1>Calm &nbsp; / &nbsp; Home</h1><p id=status>Connecting…</p><main hidden>
<h2>Favourites</h2><div id=favs></div><h2>Rows</h2><div id=rows></div>
<h2>Hidden keywords</h2><input id=words maxlength=500><h2>Custom colours</h2>
<input id=colors placeholder="Start, end, accent · 6 hex digits each"><button id=save>Review on TV</button></main>
<script>
const headers={'X-Calm':location.hash.slice(1)}, el=id=>document.getElementById(id);
let data;
function show(id){
 const root=el(id), list=data[id]; root.replaceChildren();
 list.forEach((v,i)=>{
 const a=document.createElement('article'),s=document.createElement('span');s.textContent=v.name;a.append(s);
 function btn(label,f){const b=document.createElement('button');b.textContent=label;b.onclick=()=>{f();show(id)};a.append(b)}
 if(id==='favs')btn(v.on?'✓':'+',()=>v.on=!v.on);
 if(i)btn('↑',()=>list.splice(i-1,0,list.splice(i,1)[0]));
 if(i+1<list.length)btn('↓',()=>list.splice(i+1,0,list.splice(i,1)[0]));
 root.append(a)
 })
}
fetch('/config',{headers}).then(r=>r.json()).then(d=>{
 data=d;show('favs');show('rows');el('words').value=d.words;el('colors').value=d.colors;
 document.querySelector('main').hidden=false;el('status').textContent='Change the order with the arrows. Tap + to add an app.'
}).catch(()=>el('status').textContent='Scan the current code on the TV.');
el('save').onclick=async()=>{const r=await fetch('/config',{method:'POST',headers,body:JSON.stringify({
 favs:data.favs.filter(v=>v.on).map(v=>v.key),rows:data.rows.map(v=>v.key),words:el('words').value,colors:el('colors').value})});
 alert(await r.text())}
</script>"""
}

@Composable internal fun PhoneSetup(vm:LauncherViewModel,ui:UiState) {
    val s=ui.settings
    val ctx=androidx.compose.ui.platform.LocalContext.current
    var server by remember { mutableStateOf<Pairing?>(null) }
    var notice by remember { mutableStateOf("Use a trusted private network. This HTTP session closes after five minutes.") }
    var session by remember { mutableIntStateOf(0) }
    fun stop() {
        val old=server
        server=null
        if(old!=null) Thread { old.stop() }.start()
    }
    DisposableEffect(Unit) { onDispose { stop() } }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { stop() }
    LaunchedEffect(session) {
        if(session==0) return@LaunchedEffect
        val ip=withContext(Dispatchers.IO) {
            runCatching { NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
                .first { it is Inet4Address && it.isSiteLocalAddress }.hostAddress }.getOrNull()
        }
        if(ip==null) { notice="No private network address found";return@LaunchedEffect }
        val model=JSONObject().apply {
            val apps=ui.orderedApps.sortedBy { s.favourites.indexOf(it.pkg).let { n -> if(n<0) Int.MAX_VALUE else n } }
            put("favs",JSONArray(apps.map { JSONObject().put("name",it.label).put("key",it.pkg).put("on",it.pkg in s.favourites) }))
            put("rows",JSONArray(s.rows.map { JSONObject().put("name",it.title).put("key",it.key) }))
            put("words",s.personal.keywords)
            put("colors",listOf(s.personal.start,s.personal.end,s.personal.tint).joinToString(",").trim(','))
        }
        val link=Pairing(ip,model) { proposal ->
            if(server!=null && vm.ui.value.settings.profile==s.profile) {
                stop()
                fun keys(id:String)=proposal.getJSONArray(id).let { arr -> (0 until arr.length()).map { arr.optString(it) } }
                val favs=keys("favs").filter { it in ui.appsByPkg && it !in s.hidden }
                val rows=keys("rows")
                val colors=proposal.optString("colors").replace("#","").split(",").map { it.trim() }
                val words=proposal.optString("words").take(500)
                android.app.AlertDialog.Builder(ctx).setTitle("Apply phone changes?")
                    .setMessage("Favourites: "+favs.mapNotNull { ui.appsByPkg[it]?.label }.joinToString()+
                        "\nRows: "+rows.mapNotNull { k -> s.rows.find { it.key==k }?.title }.joinToString()+
                        "\nBlocked: "+words+"\nColours: "+colors.joinToString().take(60))
                    .setNegativeButton("Discard",null).setPositiveButton("Apply") { _,_ ->
                        if(vm.ui.value.settings.profile==s.profile) {
                            vm.reorder(favs,rows,words)
                            if(colors.size==3 && colors.all { it.matches(Regex("[a-fA-F0-9]{6}")) })
                                vm.personal { it.copy(start=colors[0],end=colors[1],tint=colors[2]) }
                        }
                    }.show()
            }
        }
        try {
            withContext(Dispatchers.IO) { link.start(5000,false) }
            server=link
            delay(300000)
        } catch (e:java.io.IOException) { notice="Network unavailable" }
        finally { if(server===link) server=null; withContext(NonCancellable+Dispatchers.IO) { link.stop() } }
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Txt(notice,size=14.sp,maxLines=2)
        val url=server?.url
        if(url==null) PillButton("Start pairing",{session++})
        else {
            val image=remember(url) {
                val bits=QRCodeWriter().encode(url,BarcodeFormat.QR_CODE,400,400)
                Bitmap.createBitmap(IntArray(160000) { if(bits[it%400,it/400]) android.graphics.Color.BLACK else android.graphics.Color.WHITE },
                    400,400,Bitmap.Config.ARGB_8888).asImageBitmap()
            }
            Image(image,"Scan to pair",Modifier.size(196.dp))
            PillButton("Stop pairing",{stop()})
        }
    }
}
