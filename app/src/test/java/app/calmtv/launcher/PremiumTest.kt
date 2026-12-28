package app.calmtv.launcher

import app.calmtv.launcher.data.*
import org.junit.Assert.*
import org.junit.Test

class PremiumTest {
    private fun video(title:String, position:Long=0L) = Program(2,"tv",title,null,null,true,"video",1200000,position)
    @Test fun filterBoundaries() {
        val f=Personal(keywords="Music, News",minimum=5,skipLive=true,maxDays=7)
        assertFalse(f.accepts(video("Evening NEWS"),false,0))
        assertFalse(f.accepts(video("Tennis").copy(live=true),false,0))
        assertTrue(f.accepts(video("Tennis").copy(durationMs=300000),false,0))
        assertFalse(f.accepts(video("Tennis").copy(durationMs=299999),false,0))
        assertTrue(f.accepts(video("Tennis").copy(durationMs=0),false,0))
        assertFalse(f.accepts(video("Tennis").copy(published=1),false,900000000))
        assertFalse(Personal().accepts(video("#Shorts"),true,0))
    }
    @Test fun recencyAndIdentity() {
        val a=video("Film").copy(externalId="tt1234567",engaged=1)
        val b=a.copy(engaged=20,pkg="other")
        val rows=listOf(RowContent(RowSpec.KODI,listOf(a),true),RowContent(
            RowSpec(RowSpec.Kind.PLAY_NEXT,"android","next","Next"),listOf(b),true))
        assertEquals(listOf(b),arrangeRows(rows,Settings(unified=true)).single().programs)
    }
    @Test fun optInAndProgress() {
        val row=RowContent(RowSpec.WATCH_LATER,listOf(video("Tennis",950000)),true)
        assertTrue(suggestions(listOf(row),Settings()).isEmpty())
        val s=Settings(personal=Personal(smart=true,customRow="Tennis"))
        assertTrue(suggestions(listOf(row),s).map { it.spec.channelKey }.containsAll(listOf("finish","short","custom","tonight")))
        assertTrue(suggestions(listOf(row),s.copy(completed=setOf("tv:video"))).isEmpty())
    }
}
