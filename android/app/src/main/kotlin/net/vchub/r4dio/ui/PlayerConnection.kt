package net.vchub.r4dio.ui

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import net.vchub.r4dio.CMD_SHUFFLE
import net.vchub.r4dio.PlaybackService

/** splits the packed technical line ("SA · MP3 · 128k") into country and codec. */
internal fun parseTechLine(techLine: String?): Pair<String?, String?> {
    val parts = techLine?.split("·")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
    val country = parts.getOrNull(0)
    val codec = parts.getOrNull(1)
    return country to codec
}

/** what [PlayerConnection] needs of a controller, so its lifecycle rules can be
 *  tested without a live MediaSession. */
interface ControllerHandle {
    val isPlaying: Boolean
    val sessionExtras: Bundle

    /** 0 means the session holds nothing yet — a cold start, not a reconnect. */
    val mediaItemCount: Int
    fun sendCustomCommand(command: String, args: Bundle = Bundle.EMPTY)
    fun release()
}

/**
 * the single controller for the whole app. every tab reads [state]; none of
 * them build a controller of their own, so there is one connect/release
 * lifecycle rather than one per screen.
 *
 * [connector] is a seam: production passes [mediaControllerConnector], tests
 * pass a fake they resolve by hand. the guard rules below are the ones worth
 * testing, and a live MediaSession cannot exercise them deterministically.
 */
class PlayerConnection(
    private val connector: (onReady: (ControllerHandle) -> Unit) -> Unit,
) {
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var controller: ControllerHandle? = null

    // true only once the controller has actually bound — a caller that wants to
    // know whether PlaybackService is running (rather than about to be started
    // by connect()) needs this, not state, which exists before the bind lands.
    val isConnected: Boolean get() = controller != null

    // the controller can arrive after release(); without this the callback would
    // hand us one nobody will ever close, keeping the session alive for the life
    // of the process.
    @Volatile private var released = false

    fun connect() {
        released = false
        connector { handle ->
            if (released) {
                handle.release()
                return@connector
            }
            controller = handle
            _state.value = uiStateFromExtras(handle.sessionExtras, _state.value)
                .copy(isPlaying = handle.isPlaying)
            // the radio plays the moment it opens, without being looked at —
            // that is the product. an empty session means a cold start, so it
            // shuffles itself; a loaded one is a reconnect and must be left
            // alone, or returning from the background would change station.
            if (handle.mediaItemCount == 0) {
                handle.sendCustomCommand(CMD_SHUFFLE)
            }
        }
    }

    fun release() {
        released = true
        controller?.release()
        controller = null
    }

    /** dropped when nothing is connected yet: a tab can be tapped before the
     *  controller resolves, and that is not a crash. */
    fun send(command: String, args: Bundle = Bundle.EMPTY) {
        controller?.sendCustomCommand(command, args)
    }

    internal fun onExtras(extras: Bundle) {
        _state.value = uiStateFromExtras(extras, _state.value)
    }

    internal fun onPlaying(isPlaying: Boolean) {
        _state.value = _state.value.copy(isPlaying = isPlaying)
    }

    /** the session's title is the song only while it differs from the station:
     *  a station with no song carries its own name there. */
    internal fun onMetadata(station: String, title: String, techLine: String) {
        val (country, codec) = parseTechLine(techLine)
        _state.value = _state.value.copy(
            stationName = station,
            nowPlaying = if (title == station) "" else title,
            country = country.orEmpty(),
            codec = codec.orEmpty(),
        )
    }
}

/** the real connector wraps Media3 and forwards its callbacks into the three
 *  internal folds above. keeps the runCatching/directExecutor shape the
 *  activity used to own. */
fun mediaControllerConnector(
    context: Context,
    conn: () -> PlayerConnection,
): (onReady: (ControllerHandle) -> Unit) -> Unit = { onReady ->
    val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    val future = MediaController.Builder(context, token)
        .setListener(object : MediaController.Listener {
            override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                conn().onExtras(extras)
            }
        })
        .buildAsync()
    future.addListener({
        val c = runCatching { future.get() }.getOrNull() ?: return@addListener
        c.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = conn().onPlaying(isPlaying)
            override fun onMediaMetadataChanged(m: androidx.media3.common.MediaMetadata) =
                conn().onMetadata(
                    (m.station ?: m.title)?.toString().orEmpty(),
                    m.title?.toString().orEmpty(),
                    m.description?.toString().orEmpty(),
                )
        })
        onReady(object : ControllerHandle {
            override val isPlaying get() = c.isPlaying
            override val sessionExtras get() = c.sessionExtras
            override val mediaItemCount get() = c.mediaItemCount
            override fun sendCustomCommand(command: String, args: Bundle) {
                c.sendCustomCommand(SessionCommand(command, Bundle.EMPTY), args)
            }
            override fun release() = c.release()
        })
    }, MoreExecutors.directExecutor())
}
