package com.mediaremote.receiver

import android.util.Log
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread

class Request(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val headers: Map<String, String>,
    val remote: String,
)

class Response(
    val status: Int,
    val type: String,
    val body: ByteArray,
    val headers: Map<String, String> = emptyMap(),
) {
    companion object {
        fun text(status: Int, s: String) =
            Response(status, "text/plain; charset=utf-8", s.toByteArray())

        fun json(o: JSONObject, status: Int = 200) =
            Response(
                status,
                "application/json; charset=utf-8",
                o.toString().toByteArray(),
                mapOf("Cache-Control" to "no-store"),
            )
    }
}

/**
 * Deliberately tiny HTTP/1.1 server: one request per connection, no keep-alive.
 * The remote polls about once a second on a local network, so this is plenty,
 * and it keeps the APK free of server libraries.
 */
class HttpServer(private val port: Int, private val handler: (Request) -> Response) {
    private val pool: ExecutorService = Executors.newFixedThreadPool(8)
    @Volatile private var socket: ServerSocket? = null

    fun start() {
        val ss = ServerSocket()
        ss.reuseAddress = true
        ss.bind(InetSocketAddress(port))
        socket = ss
        thread(name = "http-accept", isDaemon = true) {
            while (!ss.isClosed) {
                val client = try {
                    ss.accept()
                } catch (e: IOException) {
                    break
                }
                pool.execute { serve(client) }
            }
        }
    }

    fun stop() {
        try {
            socket?.close()
        } catch (_: IOException) {
        }
        socket = null
        pool.shutdownNow()
    }

    private fun serve(s: Socket) {
        s.use {
            try {
                s.soTimeout = 5000
                val input = BufferedInputStream(s.getInputStream())
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val i = line.indexOf(':')
                    if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
                }

                // Drain any small body; all parameters travel in the query string.
                val len = headers["content-length"]?.toIntOrNull() ?: 0
                if (len in 1..65536) {
                    var left = len
                    val buf = ByteArray(1024)
                    while (left > 0) {
                        val n = input.read(buf, 0, minOf(buf.size, left))
                        if (n < 0) break
                        left -= n
                    }
                }

                val target = parts[1]
                val q = target.indexOf('?')
                val path = URLDecoder.decode(if (q >= 0) target.substring(0, q) else target, "UTF-8")
                val query = if (q >= 0) parseQuery(target.substring(q + 1)) else emptyMap()
                val req = Request(parts[0].uppercase(), path, query, headers, s.inetAddress?.hostAddress ?: "")

                val res = try {
                    handler(req)
                } catch (e: Exception) {
                    Log.w(TAG, "Handler failed for ${req.path}", e)
                    Response.text(500, "Error: ${e.message}")
                }
                write(s.getOutputStream(), res, req.method == "HEAD")
            } catch (_: IOException) {
                // Client went away; nothing to do.
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString("ISO-8859-1")
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
            if (out.size() > 8192) throw IOException("Line too long")
        }
        return out.toString("ISO-8859-1")
    }

    private fun parseQuery(qs: String): Map<String, String> =
        qs.split('&').filter { it.isNotEmpty() }.associate { pair ->
            val i = pair.indexOf('=')
            if (i < 0) URLDecoder.decode(pair, "UTF-8") to ""
            else URLDecoder.decode(pair.substring(0, i), "UTF-8") to URLDecoder.decode(pair.substring(i + 1), "UTF-8")
        }

    private fun write(out: OutputStream, res: Response, headOnly: Boolean) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ${res.status} ${reason(res.status)}\r\n")
        sb.append("Content-Type: ${res.type}\r\n")
        sb.append("Content-Length: ${res.body.size}\r\n")
        sb.append("Connection: close\r\n")
        res.headers.forEach { (k, v) -> sb.append("$k: $v\r\n") }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        if (!headOnly) out.write(res.body)
        out.flush()
    }

    private fun reason(code: Int) = when (code) {
        200 -> "OK"
        401 -> "Unauthorized"
        404 -> "Not Found"
        429 -> "Too Many Requests"
        else -> if (code >= 500) "Server Error" else "Status"
    }

    companion object {
        private const val TAG = "HttpServer"
    }
}
