package app.calmtv.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calmtv.launcher.data.Personal
import java.time.LocalTime
import kotlinx.coroutines.*
import kotlin.math.*

internal data class Forecast(val text:String="",val up:LocalTime?=null,val down:LocalTime?=null)
internal val LocalForecast=staticCompositionLocalOf { Forecast() }

@Composable internal fun forecast(coords:String): Forecast {
    val result by produceState(Forecast(),coords) {
        value=Forecast()
        val parts=coords.split(",").mapNotNull { it.trim().toDoubleOrNull() }
        if(parts.size!=2 || parts[0] !in -90.0..90.0 || parts[1] !in -180.0..180.0) return@produceState
        while(true) {
            val next=withContext(Dispatchers.IO) {
                runCatching {
                    val endpoint="https://api.open-meteo.com/v1/forecast?latitude=${parts[0]}&longitude=${parts[1]}&current=temperature_2m&daily=sunrise,sunset&timezone=auto&forecast_days=1"
                    val c=java.net.URL(endpoint).openConnection().apply { connectTimeout=4000;readTimeout=4000 }
                    val doc=org.json.JSONObject(c.getInputStream().bufferedReader().use { it.readText() })
                    fun time(key:String)=LocalTime.parse(doc.getJSONObject("daily").getJSONArray(key).getString(0).substringAfter("T"))
                    val up=time("sunrise")
                    val down=time("sunset")
                    val temp=doc.getJSONObject("current").getDouble("temperature_2m").roundToInt()
                    Forecast("$temp°C   ↑ $up   ↓ $down   ·   Open-Meteo",up,down)
                }.getOrNull()
            }
            if(next!=null) value=next
            delay(1800000)
        }
    }
    return if(coords.isBlank()) Forecast() else result
}

internal fun Personal.paint(base:Palette): Palette {
    if (listOf(start,end,tint).any { !it.matches(Regex("[a-fA-F0-9]{6}")) }) return base
    fun rgb(text:String)=Color(android.graphics.Color.parseColor("#$text"))
    return palette(app.calmtv.launcher.data.ThemeId.OLED,0).copy(glow=listOf(rgb(start),rgb(end)),
        ring=rgb(tint),accent=rgb(tint),direction=direction)
}

@Composable internal fun PhotoLayer(uri:String, dim:Int, fade:Boolean) {
    val ctx=LocalContext.current
    val request=remember(uri,fade) { coil.request.ImageRequest.Builder(ctx).data(android.net.Uri.parse(uri))
        .crossfade(if(fade) 850 else 0).build() }
    coil.compose.AsyncImage(request,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=dim.coerceIn(0,100)/100f)))
}

@Composable internal fun Dial(time:LocalTime, ink:Color) {
    Canvas(Modifier.size(148.dp)) {
        val r=size.minDimension/2
        fun point(n:Float,dist:Float):Offset {
            val a=2*PI*n-PI/2
            return center+Offset(cos(a).toFloat(),sin(a).toFloat())*(r*dist)
        }
        repeat(60) { i -> drawLine(ink,point(i/60f,if(i%5==0) .84f else .94f),point(i/60f,1f),if(i%5==0) 3.dp.toPx() else 1.dp.toPx()) }
        drawLine(ink,center,point((time.hour+time.minute/60f)/12f,.52f),5.dp.toPx())
        drawLine(ink,center,point(time.minute/60f,.76f),3.dp.toPx())
        drawCircle(ink,4.dp.toPx())
    }
}

@Composable internal fun HomeWidgets() {
    val message=listOf(LocalPersonal.current.widget,LocalForecast.current.text).filter { it.isNotBlank() }.joinToString("    ·    ")
    if(message.isNotEmpty()) Txt(message,Modifier.padding(horizontal=SideMargin),size=14.sp)
}
