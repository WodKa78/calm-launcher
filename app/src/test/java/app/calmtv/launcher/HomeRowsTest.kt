package app.calmtv.launcher

import app.calmtv.launcher.data.*
import org.junit.Assert.*
import org.junit.Test

class HomeRowsTest {
    private fun video(id: Long, pos: Long = 10) = Program(id, "tv", "Title", null, null, true, "uri:$id", 100, pos)
    private val kodi = RowContent(RowSpec.KODI, listOf(video(1).copy(kodiRef = "movieid:1")), true)
    private val next = RowContent(RowSpec(RowSpec.Kind.PLAY_NEXT, "android", "play_next", "Next"),
        listOf(video(2), video(2), video(3,100), video(4)), true)
    @Test fun combined() {
        val row = arrangeRows(listOf(kodi,next), Settings(unified = true)).single()
        assertEquals(listOf(1L,2L,4L), row.programs.map { it.id })
        assertEquals("movieid:1", row.programs.first().kodiRef)
    }
    @Test fun limitAndPosition() {
        val row = arrangeRows(listOf(next,kodi), Settings(unified = true, limits = mapOf(next.spec.key to 1))).single()
        assertEquals(listOf(video(2)), row.programs)
    }
    @Test fun separateAndMissing() {
        assertEquals(listOf(next,kodi), arrangeRows(listOf(next,kodi), Settings()))
        assertEquals(listOf(next), arrangeRows(listOf(next), Settings(unified = true)))
        assertTrue(arrangeRows(emptyList(), Settings()).isEmpty())
    }
}
