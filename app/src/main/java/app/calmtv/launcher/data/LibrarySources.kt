package app.calmtv.launcher.data

import app.calmtv.launcher.RowContent
import android.content.Context
import android.net.Uri
import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*

internal data class Source(val name:String,val pkg:String)
internal val sources=listOf(Source("Jellyfin","org.jellyfin.androidtv"),Source("Emby","tv.emby.embyatv"),
    Source("Plex","com.plexapp.android"),Source("Trakt","calm.trakt"))

internal class LibrarySources(context:Context) {
    private val db=context.getSharedPreferences("libraries",Context.MODE_PRIVATE)
    private fun key(profile:String,name:String) = "server.$profile.$name"
    fun configured(profile:String,name:String) = db.contains(key(profile,name))
    fun configure(profile:String,name:String,base:String,user:String,token:String) {
        val k=key(profile,name)
        if(token.isEmpty()) { db.edit().remove(k).apply();return }
        val url=if(name=="Trakt") "https://api.trakt.tv" else base.trimEnd('/')
        val parsed=URL(url)
        require(parsed.protocol=="https" && parsed.host.isNotBlank() && parsed.userInfo==null &&
            parsed.query==null && parsed.ref==null)
        require(token.none { it.isISOControl() } && user.none { it.isISOControl() })
        val record=JSONArray(listOf(url,user,token))
        db.edit().putString(k,Vault.seal(record.toString(),k)).apply()
    }
    suspend fun read(profile:String, source:Source):List<RowContent> = withContext(Dispatchers.IO) {
        val k=key(profile,source.name)
        val doc=JSONArray(Vault.open(db.getString(k,null) ?: return@withContext emptyList(),k))
        val base=doc.getString(0)
        val user=doc.getString(1)
        val token=doc.getString(2)
        fun fetch(path:String):String {
            val c=URL(base+path).openConnection() as HttpsURLConnection
            try {
                c.instanceFollowRedirects=false
                c.connectTimeout=4500
                c.readTimeout=6000
                c.setRequestProperty("Accept","application/json")
                when(source.name) {
                    "Trakt" -> {
                        c.setRequestProperty("Authorization","Bearer $token")
                        c.setRequestProperty("trakt-api-version","2")
                        c.setRequestProperty("trakt-api-key",user)
                    }
                    "Plex" -> c.setRequestProperty("X-Plex-Token",token)
                    else -> c.setRequestProperty("X-Emby-Token",token)
                }
                require(c.responseCode==200)
                return c.inputStream.bufferedReader().use { reader ->
                    val out=StringBuilder()
                    val buf=CharArray(8192)
                    while(true) {
                        val n=reader.read(buf)
                        if(n<0) break
                        require(out.length+n<=4_000_000)
                        out.append(buf,0,n)
                    }
                    out.toString()
                }
            } finally { c.disconnect() }
        }
        fun cards(raw:JSONArray):List<Program> = (0 until minOf(raw.length(),40)).mapNotNull { i ->
            val obj=raw.optJSONObject(i) ?: return@mapNotNull null
            val item=obj.optJSONObject("movie") ?: obj.optJSONObject("show") ?: obj
            val title=item.optString("Name",item.optString("title"))
            if(title.isBlank()) return@mapNotNull null
            val id=item.optString("Id",item.optString("ratingKey",item.optJSONObject("ids")?.optString("slug").orEmpty()))
            val url=when(source.name) {
                "Trakt" -> "https://trakt.tv/"+(if(obj.has("movie")) "movies/" else "shows/")+Uri.encode(id)
                "Plex" -> base+"/web/index.html#!/details?key="+Uri.encode("/library/metadata/$id")
                else -> base+"/web/index.html#!/details?id="+Uri.encode(id)
            }
            val poster=when(source.name) {
                "Plex" -> item.optString("thumb").takeIf { it.startsWith("/library/") }?.let { base+it }
                "Trakt" -> null
                else -> base+"/Items/"+Uri.encode(id)+"/Images/Primary?maxWidth=380"
            }
            val duration=item.optLong("RunTimeTicks")/10000+item.optLong("duration")+item.optLong("runtime")*60000
            val position=(item.optJSONObject("UserData")?.optLong("PlaybackPositionTicks") ?: 0L)/10000 + item.optLong("viewOffset")
            val external=item.optJSONObject("ProviderIds")?.optString("Imdb") ?: item.optJSONObject("ids")?.optString("imdb")
            Program(i.toLong(),source.pkg,title,item.optString("SeriesName"),poster,false,url,duration,position,
                description=source.name,externalId=external?.takeIf { it.matches(Regex("tt[0-9]+")) },
                published=item.optLong("addedAt")*1000,engaged=item.optLong("lastViewedAt")*1000)
        }
        fun row(kind:String, array:JSONArray)= RowContent(RowSpec(RowSpec.Kind.CHANNEL,source.pkg,
            "library.$kind",source.name+" · "+kind),cards(array),true)
        when(source.name) {
            "Trakt" -> listOf(row("Watchlist",JSONArray(fetch("/sync/watchlist/movies?limit=40"))),
                row("Series",JSONArray(fetch("/sync/watchlist/shows?limit=40"))))
            "Plex" -> listOf("Continue watching" to "/library/onDeck","Recently added" to "/library/recentlyAdded").map { (label,path) ->
                row(label,JSONObject(fetch(path+"?X-Plex-Container-Start=0&X-Plex-Container-Size=40"))
                    .getJSONObject("MediaContainer").optJSONArray("Metadata") ?: JSONArray())
            }
            else -> {
                val path="/Users/"+Uri.encode(user)+"/Items/"
                listOf(row("Continue watching",JSONObject(fetch(path+"Resume?Limit=40&Fields=ProviderIds")).getJSONArray("Items")),
                    row("Recently added",JSONArray(fetch(path+"Latest?Limit=40&Fields=ProviderIds"))))
            }
        }.filter { it.programs.isNotEmpty() }
    }
}
