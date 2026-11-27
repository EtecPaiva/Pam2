package com.tomboseguro.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.content.res.ColorStateList
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var database: FallDatabaseHelper
    private lateinit var statusText: TextView
    private lateinit var magnitudeText: TextView
    private lateinit var countText: TextView
    private lateinit var historyContainer: LinearLayout
    private lateinit var permissionText: TextView
    private var pendingStartAfterPermission = false

    private val handler = Handler(Looper.getMainLooper())
    private val refreshTask = object : Runnable {
        override fun run() {
            refreshScreen()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = FallDatabaseHelper(this)
        buildScreen()
        refreshScreen()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(28))
            setBackgroundColor(Color.rgb(246, 248, 252))
        }
        scroll.addView(root)

        val title = TextView(this).apply {
            text = "TomboSeguro"
            textSize = 27f
            setTextColor(Color.rgb(23, 59, 115))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Detecção de queda do celular pelo acelerômetro"
            textSize = 14f
            setTextColor(Color.DKGRAY)
            setPadding(0, dp(4), 0, dp(16))
        }
        root.addView(subtitle)

        statusText = addInfoCard(root, "Monitoramento parado")
        magnitudeText = addText(root, "Aceleração atual: aguardando leitura", 15f, Color.DKGRAY)
        countText = addText(root, "Quedas registradas: 0", 16f, Color.rgb(23, 59, 115), true)

        permissionText = addText(
            root,
            "O monitoramento funciona com uma notificação permanente. A detecção é feita pelo acelerômetro, sem depender do phyphox ou do Physics Toolbox.",
            13f,
            Color.DKGRAY
        )

        addButton(root, "Iniciar monitoramento", Color.rgb(31, 111, 65)) {
            requestNotificationThenStart()
        }
        addButton(root, "Parar monitoramento", Color.rgb(150, 55, 55)) {
            val stopIntent = Intent(this, FallDetectionService::class.java).apply {
                action = FallDetectionService.ACTION_STOP
            }
            startService(stopIntent)
            refreshScreen()
        }
        addButton(root, "Registrar evento de TESTE", Color.rgb(68, 91, 130)) {
            // Este botão testa apenas o banco de dados. Não representa uma queda detectada.
            database.insertEvent(
                System.currentTimeMillis(),
                FallDatabaseHelper.TYPE_TEST,
                2.8,
                150L
            )
            refreshScreen()
        }

        val historyTitle = addText(root, "Histórico de eventos", 19f, Color.rgb(23, 59, 115), true)
        historyTitle.setPadding(0, dp(18), 0, dp(8))
        historyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(historyContainer)

        val footer = TextView(this).apply {
            text = "Os registros ficam salvos somente neste aparelho. Os limites de detecção são iniciais e precisam ser testados e ajustados."
            textSize = 12f
            setTextColor(Color.GRAY)
            setPadding(0, dp(20), 0, 0)
        }
        root.addView(footer)
        setContentView(scroll)
    }

    private fun addInfoCard(parent: LinearLayout, text: String): TextView {
        val card = TextView(this).apply {
            this.text = text
            textSize = 17f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.rgb(23, 59, 115))
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(Color.WHITE)
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
        parent.addView(card, params)
        return card
    }

    private fun addText(
        parent: LinearLayout,
        text: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {
        val view = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, dp(5), 0, dp(5))
        }
        parent.addView(view)
        return view
    }

    private fun addButton(parent: LinearLayout, label: String, color: Int, onClick: () -> Unit) {
        val button = Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(color)
            setOnClickListener { onClick() }
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(5)
            bottomMargin = dp(5)
        }
        parent.addView(button, params)
    }

    private fun requestNotificationThenStart() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingStartAfterPermission = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            return
        }
        startMonitoringService()
    }

    private fun startMonitoringService() {
        val intent = Intent(this, FallDetectionService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        handler.postDelayed({ refreshScreen() }, 500L)
    }

    @Deprecated("Deprecated in Android API; retained for compatibility with minSdk 26")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_NOTIFICATIONS && pendingStartAfterPermission) {
            pendingStartAfterPermission = false
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startMonitoringService()
            } else {
                permissionText.text = "Permissão de notificação negada. Autorize as notificações para acompanhar o serviço de monitoramento."
            }
        }
    }

    private fun refreshScreen() {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val running = prefs.getBoolean(KEY_MONITORING, false)
        statusText.text = if (running) {
            "● Monitoramento ATIVO"
        } else {
            "○ Monitoramento parado"
        }
        statusText.setTextColor(if (running) Color.rgb(31, 111, 65) else Color.rgb(23, 59, 115))

        val magnitude = prefs.getFloat(KEY_LAST_MAGNITUDE_G, Float.NaN)
        val lastReading = prefs.getLong(KEY_LAST_READING_WALL_MS, 0L)
        val readingIsRecent = lastReading > 0L && System.currentTimeMillis() - lastReading < 5000L
        magnitudeText.text = if (magnitude.isNaN() || !readingIsRecent) {
            "Aceleração atual: sem leitura recente"
        } else {
            "Aceleração resultante atual: %.2f g".format(Locale("pt", "BR"), magnitude)
        }

        countText.text = "Quedas registradas: ${database.countDetectedFalls()}"
        renderHistory()
    }

    private fun renderHistory() {
        historyContainer.removeAllViews()
        val events = database.getRecentEvents(40)
        if (events.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Nenhum evento registrado ainda."
                textSize = 14f
                setTextColor(Color.GRAY)
                setPadding(0, dp(8), 0, dp(8))
            }
            historyContainer.addView(empty)
            return
        }

        val dateFormat = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm:ss", Locale("pt", "BR"))
        events.forEach { event ->
            val label = if (event.type == FallDatabaseHelper.TYPE_TEST) "[TESTE]" else "[QUEDA]"
            val text = TextView(this).apply {
                this.text = "$label ${dateFormat.format(Date(event.timestampMs))}\n" +
                    "Impacto: %.2f g • Queda livre: %d ms".format(Locale("pt", "BR"), event.peakG, event.freeFallMs)
                textSize = 14f
                setTextColor(if (event.type == FallDatabaseHelper.TYPE_TEST) Color.GRAY else Color.rgb(35, 65, 95))
                setPadding(dp(12), dp(10), dp(12), dp(10))
                setBackgroundColor(Color.WHITE)
            }
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(7) }
            historyContainer.addView(text, params)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refreshTask)
        handler.post(refreshTask)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshTask)
        super.onPause()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQUEST_NOTIFICATIONS = 700
        private const val PREFS_NAME = "tomboseguro_state"
        private const val KEY_MONITORING = "monitoring"
        private const val KEY_LAST_MAGNITUDE_G = "last_magnitude_g"
        private const val KEY_LAST_READING_WALL_MS = "last_reading_wall_ms"
    }
}
