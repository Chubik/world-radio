package net.vchub.r4dio

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTextTest {
    private val station = "RadiumFM Kyiv"
    private val tech = "UA · MP3 · 128k"

    @Test
    fun a_song_takes_the_title_and_the_station_moves_to_the_artist() {
        assertEquals(
            SessionText(title = "RadiumFM - Neon Rain", artist = station),
            sessionText(station, tech, "RadiumFM - Neon Rain"),
        )
    }

    @Test
    fun a_new_song_replaces_the_previous_one() {
        val first = sessionText(station, tech, "First")
        val second = sessionText(station, tech, "Second")
        assertEquals("First", first.title)
        assertEquals("Second", second.title)
        assertEquals(station, second.artist)
    }

    // a station change starts with no song: the display must be exactly what a
    // station without icy titles gets, never the previous station's song.
    @Test
    fun without_a_song_the_station_and_the_technical_line_show_as_before() {
        assertEquals(SessionText(title = station, artist = tech), sessionText(station, tech, ""))
    }

    @Test
    fun an_empty_stream_title_reads_as_no_song() {
        assertEquals("", songFromStreamTitle(""))
        assertEquals("", songFromStreamTitle("   "))
        assertEquals("", songFromStreamTitle(null))
        assertEquals(SessionText(station, tech), sessionText(station, tech, songFromStreamTitle(" ")))
    }

    // some stations send a bare separator between songs
    @Test
    fun a_title_of_punctuation_alone_reads_as_no_song() {
        assertEquals("", songFromStreamTitle(" - "))
    }

    @Test
    fun cyrillic_passes_through_untouched() {
        assertEquals("Океан Ельзи - Обійми", songFromStreamTitle(" Океан Ельзи - Обійми "))
    }
}
