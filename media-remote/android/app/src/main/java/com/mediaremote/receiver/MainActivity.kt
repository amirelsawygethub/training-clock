package com.mediaremote.receiver

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * Setup screen on the tablet: grant media access, then show a QR code the
 * iPhone camera can scan to open the remote. Built in code to stay dependency-free.
 */
class MainActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var accessStatus: TextView
    private lateinit var accessButton: Button
    private lateinit var restrictedHint: TextView
    private lateinit var appInfoButton: Button
    private lateinit var serverStatus: TextView
    private lateinit var serverButton: Button
    private lateinit var qrImage: ImageView
    private lateinit var urlText: TextView
    private lateinit var pinText: TextView
    private var lastQrUrl: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContentView(buildUi())
        RemoteService.start(this)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        ui.postDelayed({ refresh() }, 600)
    }

    private fun refresh() {
        val access = MediaBridge(this).hasAccess()
        accessStatus.text = if (access) "1. Media access: ON" else "1. Media access: OFF"
        accessStatus.setTextColor(if (access) GREEN else AMBER)
        accessButton.visibility = if (access) View.GONE else View.VISIBLE
        restrictedHint.visibility = if (access) View.GONE else View.VISIBLE
        appInfoButton.visibility = if (access) View.GONE else View.VISIBLE

        val running = RemoteService.running
        serverStatus.text = when {
            running -> "2. Remote server: running"
            RemoteService.lastError != null -> "2. Remote server: ${RemoteService.lastError}"
            else -> "2. Remote server: stopped"
        }
        serverStatus.setTextColor(if (running) GREEN else AMBER)
        serverButton.text = if (running) "Stop server" else "Start server"

        val ip = Net.localIp()
        val pin = Pin.get(this)
        if (ip == null) {
            urlText.text = "Connect this tablet to Wi-Fi (or turn on its hotspot) to get an address."
            qrImage.visibility = View.GONE
            lastQrUrl = null
        } else {
            val url = Net.remoteUrl(ip, pin)
            urlText.text = "http://$ip:${RemoteService.PORT}"
            if (url != lastQrUrl) {
                qrImage.setImageBitmap(qr(url, 720))
                lastQrUrl = url
            }
            qrImage.visibility = if (running) View.VISIBLE else View.GONE
        }
        pinText.text = "PIN  $pin"
    }

    private fun buildUi(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(24), dp(24), dp(32))
            gravity = Gravity.CENTER_HORIZONTAL
        }

        col.addView(text("Media Remote", 28f, Color.WHITE, bold = true))
        col.addView(text("Control this tablet's video and music from your iPhone over Wi-Fi.", 16f, MUTED))
        col.addView(space(20))

        accessStatus = text("", 18f, Color.WHITE, bold = true)
        col.addView(accessStatus)
        accessButton = button("Grant media access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        col.addView(accessButton)
        restrictedHint = text(
            "Find \"Media Remote\" in the list and switch it on. If Android says the setting is " +
                "restricted, tap \"App info\" below, open the ⋮ menu, choose \"Allow restricted settings\", " +
                "then try again.",
            14f, MUTED,
        )
        col.addView(restrictedHint)
        appInfoButton = button("App info") {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
            )
        }
        col.addView(appInfoButton)
        col.addView(space(16))

        serverStatus = text("", 18f, Color.WHITE, bold = true)
        col.addView(serverStatus)
        serverButton = button("") {
            if (RemoteService.running) RemoteService.stop(this) else RemoteService.start(this)
            ui.postDelayed({ refresh() }, 600)
        }
        col.addView(serverButton)
        col.addView(space(16))

        col.addView(text("3. On the iPhone, open the Camera and point it at this code.", 18f, Color.WHITE, bold = true))
        qrImage = ImageView(this).apply {
            setBackgroundColor(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(dp(280), dp(280)).apply {
                topMargin = dp(12)
                bottomMargin = dp(12)
            }
        }
        col.addView(qrImage)
        urlText = text("", 20f, Color.WHITE, bold = true)
        col.addView(urlText)
        pinText = text("", 26f, ACCENT, bold = true).apply { typeface = Typeface.MONOSPACE }
        col.addView(pinText)
        col.addView(
            text(
                "In Safari, tap Share, then \"Add to Home Screen\" to keep the remote as an app icon.",
                14f, MUTED,
            ),
        )
        col.addView(button("New PIN (disconnects paired phones)") {
            Pin.regenerate(this)
            refresh()
        })

        return ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(col)
        }
    }

    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        gravity = Gravity.CENTER
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(6) }
    }

    private fun space(h: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(h))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun qr(content: String, size: Int): Bitmap {
        val matrix = QRCodeWriter().encode(
            content, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1),
        )
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                pixels[y * size + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.RGB_565)
    }

    companion object {
        private val BG = Color.rgb(15, 17, 21)
        private val MUTED = Color.rgb(160, 168, 180)
        private val ACCENT = Color.rgb(88, 166, 255)
        private val GREEN = Color.rgb(63, 185, 80)
        private val AMBER = Color.rgb(240, 180, 60)
    }
}
