package net.vchub.r4dio

/**
 * what the media session says about the stream, kept free of android types so
 * the fold can be unit tested. the session is what the notification, the lock
 * screen and a car over bluetooth all read.
 */
data class SessionText(val title: String, val artist: String)

/** the song leads when the stream names one, with the station under it;
 *  otherwise the station leads over its technical line, as it always has. */
fun sessionText(station: String, techLine: String, song: String): SessionText =
    if (song.isBlank()) SessionText(station, techLine) else SessionText(song, station)

/** an icy StreamTitle as a song, or "" when it names nothing: stations send
 *  empty titles, and some a bare separator, between songs. */
fun songFromStreamTitle(streamTitle: String?): String {
    val title = streamTitle.orEmpty().trim()
    return if (title.any { it.isLetterOrDigit() }) title else ""
}
