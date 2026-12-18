package com.asn.skydivearm7

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.util.Base64
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val screenCaptureRequest = 4101
    private val audioPermissionRequest = 4102
    private val voiceInputRequest = 4103
    private val documentRequest = 4104

    private val mainHandler = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(100, TimeUnit.SECONDS)
        .build()

    private val conversation = mutableListOf<JSONObject>()
    private var currentChatId = System.currentTimeMillis().toString()
    private var currentChatTitle = "Yeni sohbet"
    private var tts: TextToSpeech? = null
    private var pendingMessage = ""
    private var lastRequestMessage = ""
    private var lastRequestImageDataUrl: String? = null
    private var isRequestInProgress = false

    private var screenProjection: MediaProjection? = null
    private var screenReader: ImageReader? = null
    private var screenDisplay: VirtualDisplay? = null

    private lateinit var endpointField: EditText
    private lateinit var accessTokenField: EditText
    private lateinit var messageField: EditText
    private lateinit var providerSpinner: Spinner
    private lateinit var statusText: TextView
    private lateinit var chatContainer: LinearLayout
    private lateinit var chatScrollView: ScrollView
    private var terminalOutputView: TextView? = null
    private var terminalDialog: AlertDialog? = null
    private var lastTerminalCommand: String = "pwd"
    private var providerOptions: List<String> = listOf("auto")
    private var providerAdapter: ArrayAdapter<String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        buildInterface()
        loadSettings()
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 18, 16, 12)
            setBackgroundColor(0xFF070D18.toInt())
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = "SKYDIVE"
            textSize = 27f
            letterSpacing = 0.13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(0xFFF3F7FF.toInt())
        }
        val subtitle = TextView(this).apply {
            text = "AI WORKSPACE  /  ARMv7"
            textSize = 10f
            letterSpacing = 0.12f
            setTextColor(0xFF8295B3.toInt())
        }
        brand.addView(title)
        brand.addView(subtitle)
        header.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val version = TextView(this).apply {
            text = "MOBILE"
            textSize = 10f
            letterSpacing = 0.08f
            setTextColor(0xFF6FE3D0.toInt())
            setPadding(10, 7, 10, 7)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF12302F.toInt())
                cornerRadius = 24f
            }
        }
        header.addView(version)
        root.addView(header, matchWidth())

        statusText = TextView(this).apply {
            text = "●  HAZIR  •  Sunucu bağlantısını kontrol et"
            textSize = 12f
            setTextColor(0xFF9AE8CF.toInt())
            setPadding(14, 12, 14, 12)
            background = panelBackground(0xFF102A2B.toInt())
        }
        root.addView(statusText, matchWidth())

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(4, 4, 4, 4)
            background = panelBackground(0xFF101B2B.toInt())
        }
        chatScrollView = ScrollView(this).apply { isFillViewport = true }
        val pageHost = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val chatPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(2, 12, 2, 20) }
        val toolsPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(2, 12, 2, 20) }
        val settingsPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(2, 12, 2, 20) }

        fun navButton(label: String, page: Int): Button = Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            minHeight = 44
            setTextColor(0xFFEAF3FF.toInt())
            background = panelBackground(0xFF1A2B42.toInt())
            setOnClickListener {
                chatPage.visibility = if (page == 0) android.view.View.VISIBLE else android.view.View.GONE
                toolsPage.visibility = if (page == 1) android.view.View.VISIBLE else android.view.View.GONE
                settingsPage.visibility = if (page == 2) android.view.View.VISIBLE else android.view.View.GONE
                statusText.text = when (page) {
                    0 -> "●  SOHBET  •  AI çalışma alanı"
                    1 -> "●  ARAÇLAR  •  Linux ve sunucu"
                    else -> "●  AYARLAR  •  Bağlantı ve modeller"
                }
            }
        }
        nav.addView(navButton("✦  SOHBET", 0), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nav.addView(navButton("▣  ARAÇLAR", 1), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        nav.addView(navButton("⚙  AYARLAR", 2), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(nav, matchWidth())

        // Chat workspace
        val chatActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val newChatButton = makeButton("+ Yeni sohbet")
        newChatButton.setOnClickListener { startNewChat() }
        val historyButton = makeButton("Sohbet geçmişi")
        historyButton.setOnClickListener { showChatHistory() }
        chatActions.addView(newChatButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 5 })
        chatActions.addView(historyButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 5 })
        chatPage.addView(chatActions, matchWidth())

        addLabel(chatPage, "MODEL SAĞLAYICISI")
        providerSpinner = Spinner(this).apply {
            providerAdapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("Otomatik (sağlayıcılar yükleniyor)")
            )
            adapter = providerAdapter
            setPadding(10, 8, 10, 8)
            background = panelBackground(0xFF17263A.toInt())
        }
        chatPage.addView(providerSpinner, matchWidth())

        addLabel(chatPage, "MESAJIN")
        messageField = EditText(this).apply {
            hint = "Bir şey sor… Kod yaz, açıkla veya fikir üret."
            minLines = 3
            maxLines = 6
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            gravity = Gravity.TOP
            textSize = 16f
            setTextColor(0xFFF5F8FF.toInt())
            setHintTextColor(0xFF8295B3.toInt())
            background = panelBackground(0xFF142237.toInt())
            setPadding(14, 13, 14, 13)
        }
        chatPage.addView(messageField, matchWidth())

        val quickTools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Özetle", "Kodu açıkla", "Planla").forEach { label ->
            val quick = makeButton(label)
            quick.textSize = 10f
            quickTools.addView(quick, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 4 })
            quick.setOnClickListener {
                val prefix = when (label) {
                    "Özetle" -> "Aşağıdaki konuyu kısa ve anlaşılır şekilde özetle: "
                    "Kodu açıkla" -> "Aşağıdaki kodu açıkla ve olası sorunları belirt: "
                    else -> "Bu işi güvenli ve uygulanabilir adımlara bölerek planla: "
                }
                messageField.setText(prefix)
                messageField.setSelection(messageField.text.length)
                messageField.requestFocus()
            }
        }
        chatPage.addView(quickTools, matchWidth())

        val sendButton = makeButton("➤  MESAJI GÖNDER")
        sendButton.setOnClickListener {
            saveSettings()
            val message = messageField.text.toString().trim()
            if (message.isNotEmpty()) sendToBackend(message, null) else statusText.text = "Önce bir mesaj yaz."
        }
        messageField.setOnEditorActionListener { _, actionId, event ->
            val enterPressed = event?.keyCode == android.view.KeyEvent.KEYCODE_ENTER &&
                event.action == android.view.KeyEvent.ACTION_UP
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND || enterPressed) {
                sendButton.performClick()
                true
            } else false
        }
        chatPage.addView(sendButton, matchWidth())

        val chatTools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val voiceButton = makeButton("🎙 Ses")
        voiceButton.setOnClickListener { startVoiceInput() }
        val fileButton = makeButton("＋ Dosya")
        fileButton.setOnClickListener { openDocumentPicker() }
        chatTools.addView(voiceButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = 4 })
        chatTools.addView(fileButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = 4 })
        chatPage.addView(chatTools, matchWidth())

        val screenButton = makeButton("▣  EKRANI ANALİZ ET")
        screenButton.setOnClickListener { requestScreenAnalysis() }
        chatPage.addView(screenButton, matchWidth())
        val retryButton = makeButton("↻  SON İSTEĞİ TEKRAR DENE")
        retryButton.setOnClickListener { retryLastRequest() }
        chatPage.addView(retryButton, matchWidth())

        addLabel(chatPage, "SOHBET")
        chatContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(2, 4, 2, 12)
        }
        chatPage.addView(chatContainer, matchWidth())

        // System and Linux tools
        addLabel(toolsPage, "SUNUCU")
        val connectionButton = makeButton("●  SUNUCU BAĞLANTISINI KONTROL ET")
        connectionButton.setOnClickListener { saveSettings(); checkConnection() }
        toolsPage.addView(connectionButton, matchWidth())
        val systemButton = makeButton("▦  SUNUCU SİSTEM DURUMU")
        systemButton.setOnClickListener { saveSettings(); checkSystemStatus() }
        toolsPage.addView(systemButton, matchWidth())
        val linuxButton = makeButton("▣  LINUX MAKİNESİ DURUMU")
        linuxButton.setOnClickListener { saveSettings(); checkLinuxStatus() }
        toolsPage.addView(linuxButton, matchWidth())
        val terminalButton = makeButton("⌘  LINUX GÜVENLİ TERMİNAL")
        terminalButton.setOnClickListener { saveSettings(); showSafeTerminal() }
        toolsPage.addView(terminalButton, matchWidth())
        val stopButton = makeButton("EKRAN YAKALAMAYI DURDUR")
        stopButton.setOnClickListener {
            cleanupScreenCapture()
            statusText.text = "Ekran yakalama durduruldu."
        }
        toolsPage.addView(stopButton, matchWidth())
        val toolNote = TextView(this).apply {
            text = "Terminal yalnızca izin verilen salt-okunur sistem komutlarını çalıştırır. Linux ajanı çevrim içi olmalıdır."
            textSize = 12f
            setTextColor(0xFF91A4BF.toInt())
            setPadding(12, 14, 12, 14)
            background = panelBackground(0xFF111D2E.toInt())
        }
        toolsPage.addView(toolNote, matchWidth())

        // Connection settings
        addLabel(settingsPage, "BACKEND ADRESİ")
        endpointField = EditText(this).apply {
            hint = "https://sunucu-adresin"
            setSingleLine(true)
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF8394AC.toInt())
            background = panelBackground(0xFF142237.toInt())
            setPadding(14, 12, 14, 12)
        }
        settingsPage.addView(endpointField, matchWidth())
        addLabel(settingsPage, "UYGULAMA ERİŞİM KODU")
        accessTokenField = EditText(this).apply {
            hint = "Erişim kodu (varsa)"
            setSingleLine(true)
            textSize = 14f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF8394AC.toInt())
            background = panelBackground(0xFF142237.toInt())
            setPadding(14, 12, 14, 12)
        }
        settingsPage.addView(accessTokenField, matchWidth())
        val saveButton = makeButton("AYARLARI KAYDET")
        saveButton.setOnClickListener { saveSettings(); statusText.text = "Ayarlar bu cihaza kaydedildi." }
        settingsPage.addView(saveButton, matchWidth())
        val refreshProvidersButton = makeButton("YAPILANDIRILMIŞ MODELLERİ YENİLE")
        refreshProvidersButton.setOnClickListener {
            val selectedProvider = providerOptions.getOrElse(providerSpinner.selectedItemPosition) { "auto" }
            statusText.text = "Sunucudaki kullanılabilir modeller alınıyor..."
            refreshProviders(selectedProvider)
        }
        settingsPage.addView(refreshProvidersButton, matchWidth())
        val privacyNote = TextView(this).apply {
            text = "Güvenlik: API sağlayıcı anahtarlarını APK içine yazma. Anahtarlar sunucu ortam değişkenlerinde tutulmalıdır. Ekran görüntüsü yalnızca sen istediğinde paylaşılır."
            textSize = 12f
            setTextColor(0xFF91A4BF.toInt())
            setPadding(12, 14, 12, 14)
            background = panelBackground(0xFF111D2E.toInt())
        }
        settingsPage.addView(privacyNote, matchWidth())

        pageHost.addView(chatPage, matchWidth())
        pageHost.addView(toolsPage, matchWidth())
        pageHost.addView(settingsPage, matchWidth())
        toolsPage.visibility = android.view.View.GONE
        settingsPage.visibility = android.view.View.GONE
        chatScrollView.addView(pageHost)
        root.addView(chatScrollView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun panelBackground(color: Int): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = 18f
            setStroke(1, 0xFF24364F.toInt())
        }
    }

    private fun addLabel(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 11f
            letterSpacing = 0.08f
            setTextColor(0xFF8FA3BF.toInt())
            setPadding(0, 18, 0, 7)
        })
    }

    private fun makeButton(textValue: String): Button {
        return Button(this).apply {
            text = textValue
            textSize = 13f
            isAllCaps = false
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(0xFFF5F9FF.toInt())
            setBackgroundColor(0xFF176B91.toInt())
            setPadding(12, 10, 12, 10)
        }
    }

    private fun matchWidth(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 10
        }
    }

    private fun loadSettings() {
        val prefs = getSharedPreferences("skydive_mobile", Context.MODE_PRIVATE)
        endpointField.setText(
            prefs.getString("endpoint", "").orEmpty().ifBlank {
                "https://skydive-mobile-arm7.onrender.com"
            }
        )
        accessTokenField.setText(prefs.getString("access_token", ""))
        val legacyIndex = prefs.getInt("provider_index", 0).coerceIn(0, 7)
        val legacyIds = listOf("auto", "gemini", "nvidia", "groq", "openrouter", "openai", "deepseek", "claude")
        val savedProvider = prefs.getString("provider_id", legacyIds[legacyIndex]) ?: "auto"
        loadConversation()
        renderConversation()
        refreshProviders(savedProvider)
    }

    private fun loadConversation() {
        val prefs = getSharedPreferences("skydive_mobile", Context.MODE_PRIVATE)
        val raw = prefs.getString("chats_json", null)
        if (raw.isNullOrBlank()) {
            conversation.clear()
            try {
                val legacy = JSONArray(prefs.getString("conversation_json", "[]") ?: "[]")
                for (i in 0 until legacy.length()) {
                    val item = legacy.optJSONObject(i) ?: continue
                    val role = item.optString("role")
                    val content = item.optString("content")
                    if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                        conversation.add(JSONObject().put("role", role).put("content", content))
                    }
                }
            } catch (_: Exception) { conversation.clear() }
            currentChatId = System.currentTimeMillis().toString()
            currentChatTitle = conversation.firstOrNull { it.optString("role") == "user" }
                ?.optString("content")?.take(36) ?: "Önceki sohbet"
            persistConversation()
            return
        }
        try {
            val chats = JSONArray(raw)
            val latest = (0 until chats.length()).mapNotNull { chats.optJSONObject(it) }
                .maxByOrNull { it.optLong("updatedAt", 0L) }
            if (latest != null) {
                currentChatId = latest.optString("id", currentChatId)
                currentChatTitle = latest.optString("title", "Sohbet")
                conversation.clear()
                val messages = latest.optJSONArray("messages") ?: JSONArray()
                for (i in 0 until messages.length()) {
                    val item = messages.optJSONObject(i) ?: continue
                    val role = item.optString("role")
                    val content = item.optString("content")
                    if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                        conversation.add(JSONObject().put("role", role).put("content", content))
                    }
                }
            }
        } catch (_: Exception) { conversation.clear() }
    }

    private fun persistConversation() {
        // Do not create empty entries in the saved chat history.
        if (conversation.isEmpty()) return
        val prefs = getSharedPreferences("skydive_mobile", Context.MODE_PRIVATE)
        val chats = try { JSONArray(prefs.getString("chats_json", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val messages = JSONArray()
        conversation.takeLast(100).forEach { messages.put(it) }
        val saved = JSONObject()
            .put("id", currentChatId)
            .put("title", currentChatTitle)
            .put("updatedAt", System.currentTimeMillis())
            .put("messages", messages)
        val rebuilt = JSONArray()
        var replaced = false
        for (i in 0 until chats.length()) {
            val item = chats.optJSONObject(i) ?: continue
            if (item.optString("id") == currentChatId) {
                rebuilt.put(saved)
                replaced = true
            } else rebuilt.put(item)
        }
        if (!replaced) rebuilt.put(saved)
        val trimmed = JSONArray()
        val ordered = (0 until rebuilt.length()).mapNotNull { rebuilt.optJSONObject(it) }
            .sortedByDescending { it.optLong("updatedAt", 0L) }.take(30)
        ordered.forEach { trimmed.put(it) }
        prefs.edit().putString("chats_json", trimmed.toString()).apply()
    }

    private fun startNewChat() {
        if (isRequestInProgress) {
            statusText.text = "Yanıt tamamlanmadan yeni sohbet açılamaz."
            return
        }
        persistConversation()
        currentChatId = System.currentTimeMillis().toString()
        currentChatTitle = "Yeni sohbet"
        conversation.clear()
        persistConversation()
        renderConversation()
        statusText.text = "Yeni sohbet başlatıldı."
    }

    private fun showChatHistory() {
        if (isRequestInProgress) {
            statusText.text = "Yanıt tamamlanmadan sohbet geçmişi değiştirilemez."
            return
        }
        persistConversation()
        val prefs = getSharedPreferences("skydive_mobile", Context.MODE_PRIVATE)
        fun readChats(): MutableList<JSONObject> {
            val raw = try { JSONArray(prefs.getString("chats_json", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
            return (0 until raw.length()).mapNotNull { raw.optJSONObject(it) }
                .sortedByDescending { it.optLong("updatedAt", 0L) }.toMutableList()
        }
        val entries = readChats()
        if (entries.isEmpty()) {
            statusText.text = "Henüz kayıtlı sohbet yok."
            return
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("KAYITLI SOHBETLER")
            .setNegativeButton("KAPAT", null)
            .create()
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 8, 18, 8)
        }
        fun saveEntries(items: List<JSONObject>) {
            val array = JSONArray()
            items.forEach { array.put(it) }
            prefs.edit().putString("chats_json", array.toString()).apply()
        }
        fun loadEntry(selected: JSONObject) {
            currentChatId = selected.optString("id")
            currentChatTitle = selected.optString("title", "Sohbet")
            conversation.clear()
            val messages = selected.optJSONArray("messages") ?: JSONArray()
            for (i in 0 until messages.length()) {
                val item = messages.optJSONObject(i) ?: continue
                conversation.add(JSONObject().put("role", item.optString("role")).put("content", item.optString("content")))
            }
            renderConversation()
            statusText.text = "Sohbet açıldı: " + currentChatTitle
            dialog.dismiss()
        }
        entries.forEach { selected ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, 5, 0, 5)
            }
            val count = selected.optJSONArray("messages")?.length() ?: 0
            val title = selected.optString("title", "Sohbet").ifBlank { "Sohbet" }
            val open = makeButton("$title  •  $count mesaj")
            open.setOnClickListener { loadEntry(selected) }
            row.addView(open, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val delete = makeButton("Sil")
            delete.setOnClickListener {
                AlertDialog.Builder(this)
                    .setTitle("Sohbet silinsin mi?")
                    .setMessage("\"$title\" sohbeti ve içindeki mesajlar kalıcı olarak silinecek.")
                    .setNegativeButton("VAZGEÇ", null)
                    .setPositiveButton("SİL") { _, _ ->
                        val remaining = readChats().filterNot { it.optString("id") == selected.optString("id") }
                        saveEntries(remaining)
                        if (currentChatId == selected.optString("id")) {
                            currentChatId = System.currentTimeMillis().toString()
                            currentChatTitle = "Yeni sohbet"
                            conversation.clear()
                            renderConversation()
                        }
                        statusText.text = "Sohbet silindi."
                        dialog.dismiss()
                        showChatHistory()
                    }
                    .show()
            }
            row.addView(delete, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = 8 })
            list.addView(row, matchWidth())
        }
        dialog.setView(list)
        dialog.show()
    }

    private fun renderConversation() {
        if (!::chatContainer.isInitialized) return
        chatContainer.removeAllViews()
        if (conversation.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Henüz mesaj yok. Bir soru yazarak sohbeti başlat."
                textSize = 14f
                setTextColor(0xFF9AAAC0.toInt())
                setPadding(14, 18, 14, 18)
                setBackgroundColor(0xFF142238.toInt())
            }
            chatContainer.addView(empty, matchWidth())
            return
        }
        conversation.takeLast(40).forEach { item ->
            val isUser = item.optString("role") == "user"
            val content = item.optString("content")
            val bubble = TextView(this).apply {
                text = (if (isUser) "SEN\\n" else "SKYDIVE AI\\n") + content
                textSize = 15f
                setTextColor(if (isUser) 0xFFFFFFFF.toInt() else 0xFFEAF1FA.toInt())
                setPadding(14, 12, 14, 12)
                setBackgroundColor(if (isUser) 0xFF174C70.toInt() else 0xFF18263A.toInt())
                setTextIsSelectable(true)
            }
            val params = matchWidth().apply {
                leftMargin = if (isUser) 34 else 0
                rightMargin = if (isUser) 0 else 34
                bottomMargin = 4
            }
            chatContainer.addView(bubble, params)
            if (!isUser) {
                val actions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                }
                val copyButton = makeButton("KOPYALA")
                copyButton.textSize = 10f
                copyButton.setOnClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Skydive AI yanıtı", content))
                    statusText.text = "Yanıt panoya kopyalandı."
                }
                val speakButton = makeButton("SESLE OKU")
                speakButton.textSize = 10f
                speakButton.setOnClickListener {
                    tts?.speak(content, TextToSpeech.QUEUE_FLUSH, null, "skydive_manual_reply")
                    statusText.text = "Yanıt sesli okunuyor."
                }
                actions.addView(copyButton)
                actions.addView(speakButton)
                chatContainer.addView(actions, matchWidth().apply {
                    leftMargin = if (isUser) 34 else 0
                    rightMargin = if (isUser) 0 else 34
                    bottomMargin = 9
                })
            }
        }
        // Keep the newest message visible after sending or opening a saved chat.
        chatScrollView.post { chatScrollView.fullScroll(android.view.View.FOCUS_DOWN) }
    }

    private fun refreshProviders(savedProvider: String = "auto") {
        val baseUrl = endpointField.text.toString().trim().trimEnd('/')
        if (!baseUrl.startsWith("https://")) return
        val request = Request.Builder().url(baseUrl + "/v1/providers").get().build()
        http.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { statusText.text = "Sağlayıcı listesi alınamadı; otomatik seçim kullanılacak." }
            }
            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string().orEmpty()
                val code = response.code
                response.close()
                if (code !in 200..299) {
                    runOnUiThread {
                        statusText.text = "Model listesi alınamadı • HTTP $code"
                    }
                    return
                }
                try {
                    val array = JSONObject(raw).optJSONArray("providers") ?: JSONArray()
                    val available = mutableListOf("auto")
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val id = item.optString("id")
                        if (item.optBoolean("configured") && id in setOf("gemini", "nvidia", "groq", "openrouter", "openai", "deepseek", "claude")) available.add(id)
                    }
                    val labels = available.map { id ->
                        when (id) {
                            "auto" -> "Otomatik (yedekli)"
                            "gemini" -> "Gemini"
                            "nvidia" -> "NVIDIA"
                            "groq" -> "Groq"
                            "openrouter" -> "OpenRouter"
                            "openai" -> "OpenAI"
                            "deepseek" -> "DeepSeek"
                            "claude" -> "Claude"
                            else -> id
                        }
                    }
                    runOnUiThread {
                        providerOptions = available
                        providerAdapter?.clear()
                        providerAdapter?.addAll(labels)
                        providerAdapter?.notifyDataSetChanged()
                        val selected = available.indexOf(savedProvider).let { if (it < 0) 0 else it }
                        providerSpinner.setSelection(selected)
                        getSharedPreferences("skydive_mobile", Context.MODE_PRIVATE).edit()
                            .putString("provider_id", available[selected]).apply()
                    }
                } catch (_: Exception) {
                    runOnUiThread { statusText.text = "Sağlayıcı listesi okunamadı." }
                }
            }
        })
    }
    private fun checkConnection() {
        val baseUrl = endpointField.text.toString().trim().trimEnd('/')
        if (!baseUrl.startsWith("https://")) {
            statusText.text = "Geçerli bir HTTPS sunucu adresi gir."
            return
        }
        statusText.text = "Sunucu kontrol ediliyor..."
        val builder = Request.Builder().url(baseUrl + "/health").get()
        val token = accessTokenField.text.toString().trim()
        if (token.isNotEmpty()) builder.header("x-app-token", token)
        http.newCall(builder.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    statusText.text = "● ÇEVRİMDIŞI • " + (e.message ?: "Sunucuya ulaşılamadı")
                    statusText.setTextColor(0xFFFF8A80.toInt())
                }
            }
            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string().orEmpty()
                val code = response.code
                response.close()
                runOnUiThread {
                    if (!response.isSuccessful) {
                        statusText.text = "● BAĞLANTI HATASI • HTTP " + code
                        statusText.setTextColor(0xFFFF8A80.toInt())
                        return@runOnUiThread
                    }
                    try {
                        val data = JSONObject(raw)
                        val providers = data.optJSONArray("configuredProviders") ?: JSONArray()
                        val names = (0 until providers.length()).map { providers.optString(it) }
                        statusText.text = "● SUNUCU ÇEVRİMİÇİ • " +
                            if (names.isEmpty()) "AI sağlayıcısı ayarlanmamış" else names.joinToString(", ")
                        statusText.setTextColor(0xFF8EE6C2.toInt())
                    } catch (_: Exception) {
                        statusText.text = "● SUNUCU ÇEVRİMİÇİ • Durum yanıtı okunamadı"
                    }
                }
            }
        })
    }

    private fun checkLinuxStatus() {
        val baseUrl = endpointField.text.toString().trim().trimEnd('/')
        if (!baseUrl.startsWith("https://")) {
            statusText.text = "Önce HTTPS backend adresini gir."
            return
        }
        statusText.text = "Linux makinesi kontrol ediliyor..."
        val builder = Request.Builder().url(baseUrl + "/v1/linux/status").get()
        val token = accessTokenField.text.toString().trim()
        if (token.isNotEmpty()) builder.header("x-app-token", token)
        http.newCall(builder.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { statusText.text = "Linux durumuna ulaşılamadı: " + (e.message ?: "bağlantı hatası") }
            }
            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string().orEmpty()
                val code = response.code
                response.close()
                runOnUiThread {
                    if (code !in 200..299) {
                        val message = try { JSONObject(raw).optString("error", "Linux ajanı henüz bağlanmadı.") }
                            catch (_: Exception) { "Linux ajanı henüz bağlanmadı." }
                        statusText.text = "Linux bağlantısı yok • " + message
                        return@runOnUiThread
                    }
                    try {
                        val data = JSONObject(raw)
                        fun gib(bytes: Long): String = String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
                        val report = buildString {
                            append(if (data.optBoolean("online")) "● ÇEVRİMİÇİ" else "● ESKİ VERİ").append("\n")
                            append("MAKİNE: ").append(data.optString("hostname")).append("\n")
                            append("SİSTEM: ").append(data.optString("platform")).append(" / ").append(data.optString("architecture")).append("\n")
                            append("CPU: ").append(data.optDouble("cpuPercent").toInt()).append("%\n")
                            append("RAM: ").append(gib(data.optLong("memoryUsedBytes"))).append(" / ").append(gib(data.optLong("memoryTotalBytes"))).append("\n")
                            append("DİSK: ").append(gib(data.optLong("diskUsedBytes"))).append(" / ").append(gib(data.optLong("diskTotalBytes"))).append("\n")
                            append("ÇALIŞMA SÜRESİ: ").append(data.optLong("uptimeSeconds")).append(" saniye\n")
                            append("SON GÜNCELLEME: ").append(data.optLong("ageSeconds")).append(" saniye önce")
                        }
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("LINUX MAKİNESİ")
                            .setMessage(report)
                            .setPositiveButton("TAMAM", null)
                            .show()
                        statusText.text = if (data.optBoolean("online")) "Linux makinesi çevrimiçi." else "Linux verisi eski; ajanı kontrol et."
                    } catch (e: Exception) {
                        statusText.text = "Linux durum yanıtı okunamadı: " + (e.message ?: "JSON hatası")
                    }
                }
            }
        })
    }


    private fun showSafeTerminal() {
        val commands = linkedMapOf(
            "Çalışma klasörü (pwd)" to "pwd",
            "Kullanıcı (whoami)" to "whoami",
            "Tarih (date)" to "date",
            "Sistem bilgisi (uname)" to "uname",
            "Çalışma süresi (uptime)" to "uptime",
            "Disk durumu (df)" to "df",
            "Bellek durumu (free)" to "free"
        )

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 8, 20, 8)
        }
        val selector = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                commands.keys.toList()
            )
        }
        val output = TextView(this).apply {
            text = "Skydive Linux terminali hazır.\nYalnızca sabit, salt-okunur tanılama komutları kullanılabilir."
            textSize = 13f
            setTextColor(0xFFE5ECF7.toInt())
            setPadding(14, 14, 14, 14)
            setBackgroundColor(0xFF101A2A.toInt())
            typeface = android.graphics.Typeface.MONOSPACE
        }
        terminalOutputView = output
        val outputScroll = ScrollView(this).apply {
            addView(output)
        }
        panel.addView(selector, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        panel.addView(outputScroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { height = 260 })

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val runButton = makeButton("ÇALIŞTIR")
        val refreshButton = makeButton("YENİLE")
        val clearButton = makeButton("TEMİZLE")
        actions.addView(runButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(refreshButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(clearButton, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        panel.addView(actions)

        val dialog = AlertDialog.Builder(this)
            .setTitle("SKYDIVE • LINUX TERMİNAL")
            .setView(panel)
            .setNegativeButton("KAPAT", null)
            .create()
        terminalDialog = dialog
        runButton.setOnClickListener {
            val command = commands.values.elementAt(selector.selectedItemPosition)
            confirmSafeTerminalCommand(command)
        }
        refreshButton.setOnClickListener {
            confirmSafeTerminalCommand(lastTerminalCommand)
        }
        clearButton.setOnClickListener {
            output.text = "Çıktı temizlendi. Yeni bir salt-okunur komut seçebilirsin."
        }
        dialog.setOnDismissListener {
            terminalOutputView = null
            terminalDialog = null
        }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92).toInt(),
            (resources.displayMetrics.heightPixels * 0.78).toInt()
        )
    }

    private fun confirmSafeTerminalCommand(command: String) {
        val allowed = setOf("pwd", "whoami", "date", "uname", "uptime", "df", "free")
        if (command !in allowed) {
            terminalOutputView?.append("\n\nBu komuta izin verilmiyor.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Komut onayı")
            .setMessage("Linux makinesinde şu salt-okunur komut çalıştırılsın mı?\n\n$command\n\nDosya değiştirme, silme veya yönetici erişimi yapılmaz.")
            .setPositiveButton("ÇALIŞTIR") { _, _ -> runSafeTerminalCommand(command) }
            .setNegativeButton("VAZGEÇ", null)
            .show()
    }

    private fun runSafeTerminalCommand(command: String) {
        val baseUrl = endpointField.text.toString().trim().trimEnd('/')
        if (!baseUrl.startsWith("https://")) {
            terminalOutputView?.append("\n\nHTTPS backend adresi geçersiz.")
            return
        }
        val allowed = setOf("pwd", "whoami", "date", "uname", "uptime", "df", "free")
        if (command !in allowed) {
            terminalOutputView?.append("\n\nBu komuta izin verilmiyor.")
            return
        }
        lastTerminalCommand = command
        terminalOutputView?.append("\n\n> $command\nİstek Linux makinesine gönderiliyor...")
        val body = JSONObject().put("command", command).toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val builder = Request.Builder().url(baseUrl + "/v1/linux/terminal/command").post(body)
        val token = accessTokenField.text.toString().trim()
        if (token.isNotEmpty()) builder.header("x-app-token", token)
        http.newCall(builder.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    terminalOutputView?.append("\nBağlantı hatası: " + (e.message ?: "bilinmeyen hata"))
                    statusText.text = "Terminal bağlantısı kurulamadı."
                }
            }
            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string().orEmpty()
                val code = response.code
                response.close()
                if (code !in 200..299) {
                    val message = try { JSONObject(raw).optString("error", "HTTP $code") } catch (_: Exception) { "HTTP $code" }
                    runOnUiThread {
                        terminalOutputView?.append("\nSunucu yanıtı: $message")
                        statusText.text = "Terminal isteği reddedildi • HTTP $code"
                    }
                    return
                }
                val requestId = try { JSONObject(raw).optString("requestId") } catch (_: Exception) { "" }
                if (requestId.isBlank()) {
                    runOnUiThread { terminalOutputView?.append("\nSunucudan geçersiz istek kimliği geldi.") }
                    return
                }
                pollSafeTerminalResult(requestId, 0)
            }
        })
    }

    private fun pollSafeTerminalResult(requestId: String, attempt: Int) {
        if (attempt >= 30) {
            runOnUiThread {
                terminalOutputView?.append("\nSonuç zaman aşımına uğradı. Linux ajanı çevrimiçi olmayabilir.")
                statusText.text = "Terminal sonucu zaman aşımına uğradı."
            }
            return
        }
        val baseUrl = endpointField.text.toString().trim().trimEnd('/')
        val builder = Request.Builder().url(baseUrl + "/v1/linux/terminal/result/" + requestId).get()
        val token = accessTokenField.text.toString().trim()
        if (token.isNotEmpty()) builder.header("x-app-token", token)
        http.newCall(builder.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.postDelayed({ pollSafeTerminalResult(requestId, attempt + 1) }, 1000)
            }
            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string().orEmpty()
                val code = response.code
                response.close()
                if (code == 202) {
                    mainHandler.postDelayed({ pollSafeTerminalResult(requestId, attempt + 1) }, 1000)
                    return
                }
                if (code !in 200..299) {
                    runOnUiThread {
                        terminalOutputView?.append("\nSonuç alınamadı • HTTP $code")
                        statusText.text = "Terminal sonucu alınamadı • HTTP $code"
                    }
                    return
                }
                val output = try { JSONObject(raw).optString("output", "Çıktı yok.") } catch (_: Exception) { "Yanıt okunamadı." }
                runOnUiThread {
                    terminalOutputView?.append("\n" + output.take(6000))
                    statusText.text = "Terminal komutu tamamlandı."
                }
            }
        })
    }

    private fun checkSystemStatus() {
        val baseUrl = endpointField.text.toString().trim().trimEnd('/')
        if (!baseUrl.startsWith("https://")) {
            statusText.text = "Önce HTTPS backend adresini gir."
            return
        }
        statusText.text = "Sunucu sistem bilgileri alınıyor..."
        val builder = Request.Builder().url(baseUrl + "/v1/system/status").get()
        val token = accessTokenField.text.toString().trim()
        if (token.isNotEmpty()) builder.header("x-app-token", token)
        http.newCall(builder.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread { statusText.text = "Sistem bilgisi alınamadı: " + (e.message ?: "bağlantı hatası") }
            }
            override fun onResponse(call: Call, response: Response) {
                val raw = response.body?.string().orEmpty()
                val code = response.code
                response.close()
                runOnUiThread {
                    if (code !in 200..299) {
                        statusText.text = "Sistem durumu alınamadı • HTTP " + code
                        return@runOnUiThread
                    }
                    try {
                        val data = JSONObject(raw)
                        val memory = data.optJSONObject("memory") ?: JSONObject()
                        val disk = data.optJSONObject("disk") ?: JSONObject()
                        fun gib(bytes: Long): String = String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
                        val report = buildString {
                            append("SUNUCU: ").append(data.optString("service")).append("\n")
                            append("ÇALIŞMA SÜRESİ: ").append(data.optLong("uptimeSeconds")).append(" saniye\n")
                            append("İŞLETİM ORTAMI: ").append(data.optString("platform")).append(" / ").append(data.optString("architecture")).append("\n")
                            append("CPU ÇEKİRDEĞİ: ").append(data.optInt("cpuCores")).append("\n")
                            append("İŞLEM BELLEĞİ (RSS): ").append(gib(memory.optLong("processRssBytes"))).append("\n")
                            append("SİSTEM BELLEĞİ: ").append(gib(memory.optLong("systemFreeBytes"))).append(" boş / ").append(gib(memory.optLong("systemTotalBytes"))).append("\n")
                            append("KÖK DOSYA SİSTEMİ: ").append(gib(disk.optLong("diskFreeBytes"))).append(" boş / ").append(gib(disk.optLong("totalBytes"))).append("\n\n")
                            append(data.optString("note"))
                        }
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("RENDER SİSTEM DURUMU")
                            .setMessage(report)
                            .setPositiveButton("TAMAM", null)
                            .show()
                        statusText.text = "Sistem bilgileri alındı."
                    } catch (e: Exception) {
                        statusText.text = "Sistem yanıtı okunamadı: " + (e.message ?: "JSON hatası")
                    }
                }
            }
        })
    }

    private fun saveSettings() {
        getSharedPreferences("skydive_mobile", Context.MODE_PRIVATE).edit()
            .putString("endpoint", endpointField.text.toString().trim())
            .putString("access_token", accessTokenField.text.toString().trim())
            .putString("provider_id", providerOptions.getOrElse(providerSpinner.selectedItemPosition) { "auto" })
            .apply()
    }

    private fun startVoiceInput() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO),
                audioPermissionRequest
            )
            return
        }
        launchSpeechRecognizer()
    }

    private fun launchSpeechRecognizer() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Skydive Mobile'a konuş")
            }
            startActivityForResult(intent, voiceInputRequest)
        } catch (e: Exception) {
            statusText.text = "Ses tanıma açılamadı: " + (e.message ?: "bilinmeyen hata")
        }
    }

    private fun openDocumentPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "text/plain"))
        }
        try {
            startActivityForResult(intent, documentRequest)
        } catch (e: Exception) {
            statusText.text = "Dosya seçici açılamadı: " + (e.message ?: "hata")
        }
    }

    private fun handleSelectedDocument(uri: Uri) {
        val mime = contentResolver.getType(uri)?.lowercase(Locale.ROOT).orEmpty()
        try {
            if (mime.startsWith("image/")) {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, bounds)
                } ?: throw IOException("Dosya okunamadı.")
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Görsel okunamadı.")
                var sample = 1
                while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 1600) sample *= 2
                val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                val bitmap = contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, options)
                } ?: throw IOException("Görsel çözümlenemedi.")
                val output = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 78, output)
                bitmap.recycle()
                val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                output.close()
                val prompt = messageField.text.toString().trim()
                    .ifBlank { "Eklediğim görseli incele ve içeriğini açıkla." }
                sendToBackend(prompt, "data:image/jpeg;base64," + encoded)
                statusText.text = "Görsel AI'ya gönderiliyor..."
            } else if (mime == "text/plain" || mime.startsWith("text/")) {
                val bytes = contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 512 * 1024) throw IOException("Metin dosyası en fazla 512 KB olabilir.")
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                } ?: throw IOException("Dosya okunamadı.")
                val originalText = String(bytes, Charsets.UTF_8)
                val fileText = originalText.take(3500)
                val prompt = messageField.text.toString().trim()
                    .ifBlank { "Eklediğim metin dosyasını özetle ve analiz et." }
                val suffix = if (originalText.length > fileText.length) "\n\n[Dosya içeriği 3500 karakterle sınırlandı.]" else ""
                sendToBackend(prompt + "\n\nDOSYA İÇERİĞİ:\n" + fileText + suffix, null)
                statusText.text = "Metin dosyası AI'ya gönderiliyor..."
            } else {
                statusText.text = "Bu dosya türü desteklenmiyor. Görsel veya metin (.txt) seç."
            }
        } catch (e: Exception) {
            statusText.text = "Dosya okunamadı: " + (e.message ?: "hata")
        }
    }

    private fun requestScreenAnalysis() {
        saveSettings()
        val endpoint = endpointField.text.toString().trim()
        if (!endpoint.startsWith("https://")) {
            statusText.text = "Önce https:// ile başlayan backend adresini gir."
            return
        }
        pendingMessage = messageField.text.toString().trim()
        if (pendingMessage.isEmpty()) {
            pendingMessage = "Ekranımda ne olduğunu açıkla ve sonraki adımları öner."
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE)
            as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), screenCaptureRequest)
    }

    @Deprecated("Compatible with Android 6.0 and older devices")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == documentRequest) {
            if (resultCode == RESULT_OK && data?.data != null) {
                handleSelectedDocument(data.data!!)
            }
            return
        }

        if (requestCode == voiceInputRequest) {
            if (resultCode == RESULT_OK && data != null) {
                val matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val spoken = matches?.firstOrNull()?.trim().orEmpty()
                if (spoken.isNotEmpty()) {
                    messageField.setText(spoken)
                    saveSettings()
                    sendToBackend(spoken, null)
                }
            }
            return
        }

        if (requestCode == screenCaptureRequest) {
            if (resultCode != RESULT_OK || data == null) {
                statusText.text = "Ekran paylaşım izni verilmedi."
                return
            }
            beginScreenCapture(resultCode, data)
        }
    }

    private fun beginScreenCapture(resultCode: Int, data: Intent) {
        try {
            val metrics = resources.displayMetrics
            val width = metrics.widthPixels
            val height = metrics.heightPixels
            val density = metrics.densityDpi

            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                as MediaProjectionManager
            screenProjection = manager.getMediaProjection(resultCode, data)
            screenReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            screenDisplay = screenProjection?.createVirtualDisplay(
                "SkydiveMobileSnapshot",
                width,
                height,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                screenReader?.surface,
                null,
                mainHandler
            )
            if (screenDisplay == null) {
                cleanupScreenCapture()
                statusText.text = "Ekran yakalama başlatılamadı."
                return
            }

            statusText.text = "İzin alındı. Önceki uygulamaya dönülüyor; görüntü yakalanacak."
            mainHandler.postDelayed({
                moveTaskToBack(true)
                mainHandler.postDelayed({ captureScreenWithRetry(0) }, 1400)
            }, 250)
        } catch (e: Exception) {
            cleanupScreenCapture()
            statusText.text = "Ekran yakalama başlatılamadı: " + (e.message ?: "hata")
        }
    }

    private fun captureScreenWithRetry(attempt: Int) {
        val image = try {
            screenReader?.acquireLatestImage()
        } catch (_: Exception) {
            null
        }

        if (image == null) {
            if (attempt < 5) {
                mainHandler.postDelayed({ captureScreenWithRetry(attempt + 1) }, 350)
            } else {
                cleanupScreenCapture()
                statusText.text = "Ekran görüntüsü alınamadı. Yeniden deneyebilirsin."
            }
            return
        }

        var dataUrl: String? = null
        try {
            dataUrl = imageToDataUrl(image)
        } catch (e: Exception) {
            statusText.text = "Görüntü işlenemedi: " + (e.message ?: "hata")
        } finally {
            image.close()
        }
        cleanupScreenCapture()
        if (dataUrl == null) {
            statusText.text = "Ekran görüntüsü işlenemedi."
        } else {
            sendToBackend(pendingMessage, dataUrl)
        }
    }

    private fun imageToDataUrl(image: Image): String? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer: ByteBuffer = plane.buffer
        val width = image.width
        val height = image.height
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width
        val paddedWidth = width + rowPadding / pixelStride

        val paddedBitmap = Bitmap.createBitmap(
            paddedWidth, height, Bitmap.Config.ARGB_8888
        )
        buffer.rewind()
        paddedBitmap.copyPixelsFromBuffer(buffer)

        val croppedBitmap = if (paddedWidth != width) {
            val crop = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
            paddedBitmap.recycle()
            crop
        } else {
            paddedBitmap
        }

        val maxSide = 1280
        val largest = maxOf(croppedBitmap.width, croppedBitmap.height)
        val finalBitmap = if (largest > maxSide) {
            val ratio = maxSide.toFloat() / largest.toFloat()
            Bitmap.createScaledBitmap(
                croppedBitmap,
                (croppedBitmap.width * ratio).toInt().coerceAtLeast(1),
                (croppedBitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== croppedBitmap) croppedBitmap.recycle() }
        } else {
            croppedBitmap
        }

        val output = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, 68, output)
        finalBitmap.recycle()
        val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        output.close()
        return "data:image/jpeg;base64," + encoded
    }

    private fun cleanupScreenCapture() {
        try { screenDisplay?.release() } catch (_: Exception) {}
        try { screenReader?.close() } catch (_: Exception) {}
        try { screenProjection?.stop() } catch (_: Exception) {}
        screenDisplay = null
        screenReader = null
        screenProjection = null
    }

    private fun retryLastRequest() {
        if (isRequestInProgress) {
            statusText.text = "Mevcut yanıt tamamlanmadan tekrar deneme başlatılamaz."
            return
        }
        if (lastRequestMessage.isBlank()) {
            statusText.text = "Tekrar denenecek bir istek yok."
            return
        }
        if (conversation.lastOrNull()?.optString("role") == "assistant") conversation.removeAt(conversation.lastIndex)
        if (conversation.lastOrNull()?.optString("role") == "user") conversation.removeAt(conversation.lastIndex)
        persistConversation()
        renderConversation()
        sendToBackend(lastRequestMessage, lastRequestImageDataUrl, true)
    }

    private fun sendToBackend(message: String, imageDataUrl: String?, isRetry: Boolean = false) {
        val baseUrl = endpointField.text.toString().trim().trimEnd('/')
        if (!baseUrl.startsWith("https://")) {
            statusText.text = "Backend adresi https:// ile başlamalı."
            return
        }
        if (message.isBlank()) {
            statusText.text = "Mesaj boş olamaz."
            return
        }
        if (isRequestInProgress) {
            statusText.text = "Önce mevcut AI yanıtının tamamlanmasını bekle."
            return
        }

        saveSettings()
        if (!isRetry) {
            lastRequestMessage = message
            lastRequestImageDataUrl = imageDataUrl
        }
        isRequestInProgress = true
        statusText.text = "AI düşünüyor..."
        if (!isRetry) messageField.setText("")

        val providerId = providerOptions.getOrElse(providerSpinner.selectedItemPosition) { "auto" }
        val history = JSONArray()
        conversation.takeLast(8).forEach { history.put(it) }
        conversation.add(JSONObject().put("role", "user").put("content", message))
        if (currentChatTitle == "Yeni sohbet") currentChatTitle = message.take(36).ifBlank { "Sohbet" }
        persistConversation()
        renderConversation()

        val payload = JSONObject()
            .put("message", message)
            .put("provider", providerId)
            .put("history", history)
        if (!imageDataUrl.isNullOrBlank()) payload.put("image_data_url", imageDataUrl)

        val body = payload.toString().toRequestBody(
            "application/json; charset=utf-8".toMediaType()
        )
        val requestBuilder = Request.Builder()
            .url(baseUrl + "/v1/assistant/respond")
            .post(body)
        val accessToken = accessTokenField.text.toString().trim()
        if (accessToken.isNotEmpty()) requestBuilder.header("x-app-token", accessToken)

        try {
            http.newCall(requestBuilder.build()).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    runOnUiThread {
                        isRequestInProgress = false
                        statusText.text = "Bağlantı hatası: " + (e.message ?: "sunucuya ulaşılamadı") +
                            " • Son isteği tekrar deneyebilirsin."
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val responseCode = response.code
                    val successful = response.isSuccessful
                    val raw = response.body?.string().orEmpty()
                    response.close()
                    runOnUiThread {
                        isRequestInProgress = false
                        if (!successful) {
                            val errorMessage = try {
                                JSONObject(raw).optString("error", "istek başarısız")
                            } catch (_: Exception) {
                                "Sunucu geçerli bir hata yanıtı döndürmedi."
                            }
                            statusText.text = "Sunucu hatası ($responseCode): $errorMessage • Tekrar deneyebilirsin."
                            return@runOnUiThread
                        }
                        try {
                            val json = JSONObject(raw)
                            val answer = json.optString("reply", "").trim()
                            if (answer.isEmpty()) {
                                statusText.text = "Sunucudan boş yanıt geldi. Son isteği tekrar deneyebilirsin."
                                return@runOnUiThread
                            }
                            conversation.add(JSONObject().put("role", "assistant").put("content", answer))
                            while (conversation.size > 100) conversation.removeAt(0)
                            persistConversation()
                            renderConversation()
                            val providerName = json.optString("provider", "")
                            val modelName = json.optString("model", "")
                            statusText.text = if (providerName.isNotBlank()) {
                                "Yanıt hazır • " + providerName + if (modelName.isNotBlank()) " / " + modelName else ""
                            } else "Yanıt hazır."
                            tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "skydive_reply")
                        } catch (e: Exception) {
                            statusText.text = "Yanıt okunamadı: " + (e.message ?: "JSON hatası") +
                                " • Son isteği tekrar deneyebilirsin."
                        }
                    }
                }
            })
        } catch (e: Exception) {
            isRequestInProgress = false
            statusText.text = "İstek başlatılamadı: " + (e.message ?: "bilinmeyen hata")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == audioPermissionRequest) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                launchSpeechRecognizer()
            } else {
                statusText.text = "Sesli kullanım için mikrofon izni gerekli."
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.setLanguage(Locale("tr", "TR"))
        }
    }

    override fun onDestroy() {
        cleanupScreenCapture()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
