package com.mediaremote.receiver

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Reads and controls whatever app is currently playing media on the tablet
 * (YouTube, VLC, Spotify, the gallery video player, ...), via Android's
 * media-session system. Requires the user to enable notification access.
 */
class MediaBridge(private val ctx: Context) {
    private val sessions = ctx.getSystemService(MediaSessionManager::class.java)
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val listener = ComponentName(ctx, MediaListener::class.java)

    fun hasAccess(): Boolean = try {
        sessions.getActiveSessions(listener)
        true
    } catch (e: SecurityException) {
        false
    }

    /** The session to control: the one that is playing, else the most recent one. */
    private fun controller(): MediaController? {
        val list = try {
            sessions.getActiveSessions(listener)
        } catch (e: SecurityException) {
            return null
        }
        return list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull()
    }

    private fun positionOf(c: MediaController): Long {
        val ps = c.playbackState ?: return 0
        var p = ps.position
        if (ps.state == PlaybackState.STATE_PLAYING && ps.lastPositionUpdateTime > 0) {
            p += ((SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime) * ps.playbackSpeed).toLong()
        }
        val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
        if (dur > 0) p = p.coerceAtMost(dur)
        return p.coerceAtLeast(0)
    }

    private fun artBitmap(md: MediaMetadata?): Bitmap? =
        md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

    fun state(): JSONObject {
        val o = JSONObject()
        val access = hasAccess()
        o.put("access", access)
        o.put("volume", audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        o.put("maxVolume", audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        o.put("muted", audio.isStreamMute(AudioManager.STREAM_MUSIC))

        val c = if (access) controller() else null
        if (c == null) {
            o.put("session", false)
            o.put("playing", audio.isMusicActive)
            return o
        }

        val md = c.metadata
        val ps = c.playbackState
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val duration = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
        val actions = ps?.actions ?: 0
        val art = artBitmap(md)

        o.put("session", true)
        o.put("app", appLabel(c.packageName))
        o.put("title", title)
        o.put("artist", artist)
        o.put("playing", ps?.state == PlaybackState.STATE_PLAYING || ps?.state == PlaybackState.STATE_BUFFERING)
        o.put("position", positionOf(c))
        o.put("duration", duration)
        o.put("canSeek", actions and PlaybackState.ACTION_SEEK_TO != 0L)
        o.put(
            "artKey",
            if (art == null) "" else "${c.packageName}|$title|${art.width}x${art.height}".hashCode().toString(16),
        )
        return o
    }

    fun artwork(): ByteArray? {
        val bmp = artBitmap(controller()?.metadata) ?: return null
        val max = 512
        val scaled = if (bmp.width > max || bmp.height > max) {
            val f = max.toFloat() / maxOf(bmp.width, bmp.height)
            Bitmap.createScaledBitmap(bmp, (bmp.width * f).toInt().coerceAtLeast(1), (bmp.height * f).toInt().coerceAtLeast(1), true)
        } else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    /** Volume changes use flag 0 so no volume popup appears on the tablet or projected screen. */
    fun command(action: String, value: String?): Boolean {
        try {
            val c = controller()
            val t = c?.transportControls
            when (action) {
                "toggle" -> when {
                    t == null -> key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                    c?.playbackState?.state == PlaybackState.STATE_PLAYING -> t.pause()
                    else -> t.play()
                }
                "play" -> if (t != null) t.play() else key(KeyEvent.KEYCODE_MEDIA_PLAY)
                "pause" -> if (t != null) t.pause() else key(KeyEvent.KEYCODE_MEDIA_PAUSE)
                "next" -> if (t != null) t.skipToNext() else key(KeyEvent.KEYCODE_MEDIA_NEXT)
                "prev" -> if (t != null) t.skipToPrevious() else key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                "stop" -> if (t != null) t.stop() else key(KeyEvent.KEYCODE_MEDIA_STOP)
                "seek" -> {
                    val ms = value?.toLongOrNull() ?: return false
                    t?.seekTo(ms.coerceAtLeast(0)) ?: return false
                }
                "skip" -> {
                    val delta = value?.toLongOrNull() ?: return false
                    if (c == null || t == null) return false
                    var target = positionOf(c) + delta
                    val dur = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
                    if (dur > 0) target = target.coerceAtMost(dur - 500)
                    t.seekTo(target.coerceAtLeast(0))
                }
                "volup" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                "voldown" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                "volset" -> {
                    val v = value?.toIntOrNull() ?: return false
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    if (audio.isStreamMute(AudioManager.STREAM_MUSIC) && v > 0) {
                        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                    }
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.coerceIn(0, max), 0)
                }
                "mute" -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0)
                else -> return false
            }
            return true
        } catch (e: SecurityException) {
            return false
        }
    }

    private fun key(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun appLabel(pkg: String): String = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }
}
