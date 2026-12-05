package com.mediaremote.receiver

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Maps HTTP requests from the iPhone to the remote page and the media API. */
class Router(private val ctx: Context) {
    private val media = MediaBridge(ctx)

    private class Strikes(var count: Int = 0, var lockedUntil: Long = 0)
    private val strikes = ConcurrentHashMap<String, Strikes>()

    fun handle(req: Request): Response = when {
        req.path == "/" || req.path == "/index.html" ->
            asset("remote/index.html", "text/html; charset=utf-8")
        req.path == "/apple-touch-icon.png" || req.path == "/apple-touch-icon-precomposed.png" ->
            Response(200, "image/png", icon, mapOf("Cache-Control" to "max-age=604800"))
        req.path.startsWith("/api/") -> api(req)
        else -> Response.text(404, "Not found")
    }

    private fun api(req: Request): Response {
        val now = System.currentTimeMillis()
        val s = strikes[req.remote]
        if (s != null && s.lockedUntil > now) {
            return Response.json(JSONObject().put("error", "locked"), 429)
        }

        val given = req.headers["x-pin"] ?: req.query["pin"] ?: ""
        if (!MessageDigest.isEqual(given.toByteArray(), Pin.get(ctx).toByteArray())) {
            val st = strikes.getOrPut(req.remote) { Strikes() }
            st.count++
            if (st.count >= MAX_STRIKES) {
                st.count = 0
                st.lockedUntil = now + LOCK_MS
            }
            return Response.json(JSONObject().put("error", "pin"), 401)
        }
        strikes.remove(req.remote)

        return when (req.path) {
            "/api/state" -> Response.json(media.state())
            "/api/cmd" -> {
                val ok = media.command(req.query["action"] ?: "", req.query["value"])
                Response.json(media.state().put("ok", ok))
            }
            "/api/art" -> media.artwork()
                ?.let { Response(200, "image/jpeg", it, mapOf("Cache-Control" to "max-age=86400")) }
                ?: Response.text(404, "No artwork")
            else -> Response.text(404, "Not found")
        }
    }

    private fun asset(name: String, type: String): Response {
        val bytes = ctx.assets.open(name).use { it.readBytes() }
        return Response(200, type, bytes, mapOf("Cache-Control" to "no-cache"))
    }

    /** Home Screen icon for the iPhone, drawn at runtime (iOS rounds the corners itself). */
    private val icon: ByteArray by lazy {
        val size = 180
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF1F6FEB.toInt()
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.color = Color.WHITE
        val tri = Path().apply {
            moveTo(70f, 52f)
            lineTo(70f, 128f)
            lineTo(132f, 90f)
            close()
        }
        c.drawPath(tri, p)
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    companion object {
        private const val MAX_STRIKES = 8
        private const val LOCK_MS = 60_000L
    }
}
