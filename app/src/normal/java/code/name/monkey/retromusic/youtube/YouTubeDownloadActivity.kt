/*
 * Copyright (c) 2026 RetroMusicPlayer contributors.
 *
 * Licensed under the GNU General Public License v3
 */
package code.name.monkey.retromusic.youtube

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import code.name.monkey.retromusic.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Pantalla de búsqueda y descarga de música desde YouTube (N2/N4/Y1).
 *
 * Flujo:
 * 1. El usuario escribe una búsqueda (ej. "Queen Bohemian Rhapsody") o pega/comparte un
 *    enlace de YouTube (`watch?v=`, `youtu.be`, `/shorts/`, `music.youtube.com`).
 * 2. Se muestran resultados con título, artista y duración (buscador NewPipe real).
 * 3. El usuario elige calidad (default = preferencia guardada) y descarga.
 * 4. El servicio encola el pedido, reintenta fallos transitorios y avisa por notificación.
 *
 * Requiere opt-in (`youtube_download_enabled`, default OFF).
 */
class YouTubeDownloadActivity : AppCompatActivity() {

    private lateinit var searchInput: EditText
    private lateinit var searchButton: Button
    private lateinit var resultsList: ListView
    private lateinit var qualitySpinner: Spinner
    private lateinit var downloadButton: Button
    private lateinit var statusText: TextView

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val searchProvider: YouTubeSearchProvider = NewPipeSearchProvider()

    private var searchJob: Job? = null
    private var lastResults: List<YouTubeSearchResult> = emptyList()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // La descarga sigue aunque el usuario niegue la notificación; sólo no se verá el aviso.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_youtube_download)

        searchInput = findViewById(R.id.yt_search_input)
        searchButton = findViewById(R.id.yt_search_button)
        resultsList = findViewById(R.id.yt_results_list)
        qualitySpinner = findViewById(R.id.yt_quality_spinner)
        downloadButton = findViewById(R.id.yt_download_button)
        statusText = findViewById(R.id.yt_status_text)

        setupQualitySpinner()

        if (!YouTubeDownloadPrefs.isEnabled(this)) {
            applyDisabledState()
            return
        }

        setStatus(getString(R.string.yt_status_engine_ready, YouTubeExtractorInfo.label()))

        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                submitInput(searchInput.text?.toString().orEmpty())
                true
            } else {
                false
            }
        }
        searchButton.setOnClickListener {
            submitInput(searchInput.text?.toString().orEmpty())
        }
        downloadButton.setOnClickListener {
            onDownloadClicked()
        }

        // Compartir desde la app de YouTube o pegar un enlace en el campo también funciona.
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    // ------------------------------------------------------------ UI helpers

    private fun setupQualitySpinner() {
        val qualities = AudioQuality.values()
        val labels = qualities.map { quality ->
            when (quality) {
                AudioQuality.BEST -> getString(R.string.yt_quality_best)
                AudioQuality.HIGH -> getString(R.string.yt_quality_high)
                AudioQuality.MEDIUM -> getString(R.string.yt_quality_medium)
                AudioQuality.LOW -> getString(R.string.yt_quality_low)
                AudioQuality.OPUS -> getString(R.string.yt_quality_opus)
            }
        }
        qualitySpinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            labels
        )
        val defaultQuality = YouTubeDownloadPrefs.youtubeDownloadQuality
        qualitySpinner.setSelection(qualities.indexOf(defaultQuality).coerceAtLeast(0), false)
    }

    private fun applyDisabledState() {
        setStatus(getString(R.string.yt_error_disabled), announce = true)
        searchInput.isEnabled = false
        searchButton.isEnabled = false
        downloadButton.isEnabled = false
        qualitySpinner.isEnabled = false
        resultsList.isEnabled = false
    }

    private fun setStatus(message: String, announce: Boolean = false) {
        statusText.text = message
        if (announce) {
            statusText.sendAccessibilityEvent(AccessibilityEvent.TYPE_ANNOUNCEMENT)
        }
    }

    private fun showError(message: String) {
        lastResults = emptyList()
        resultsList.adapter = null
        setStatus(message, announce = true)
    }

    private fun showResults(results: List<YouTubeSearchResult>, checkedIndex: Int) {
        lastResults = results
        val titles = results.map { result ->
            val durationSec = (result.durationMs / 1000).coerceAtLeast(0)
            val artist = result.artist.ifBlank { "YouTube" }
            "${result.title} — $artist (${durationSec}s)"
        }
        resultsList.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_single_choice,
            titles
        )
        if (checkedIndex in results.indices) {
            resultsList.setItemChecked(checkedIndex, true)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("text/") != true) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (shared.isEmpty()) return
        searchInput.setText(shared)
        when (val input = YouTubeInputParser.parse(shared)) {
            is YouTubeInput.Video -> enqueueVideo(input.videoId, null, null)
            is YouTubeInput.InvalidUrl -> setStatus(getString(R.string.yt_error_invalid_url), true)
            is YouTubeInput.Query -> submitInput(shared)
        }
    }

    // --------------------------------------------------------------- acciones

    private fun submitInput(raw: String) {
        if (!YouTubeDownloadPrefs.isEnabled(this)) {
            applyDisabledState()
            return
        }
        if (raw.isBlank()) {
            setStatus(getString(R.string.yt_status_select), announce = true)
            return
        }
        searchJob?.cancel()
        searchJob = scope.launch {
            try {
                when (val input = YouTubeInputParser.parse(raw)) {
                    is YouTubeInput.InvalidUrl -> showError(getString(R.string.yt_error_invalid_url))
                    is YouTubeInput.Video -> resolveAndShow(input.videoId)
                    is YouTubeInput.Query -> runSearch(input.query)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showError(getString(R.string.yt_error_search_failed))
            }
        }
    }

    private suspend fun runSearch(query: String) {
        setStatus(getString(R.string.yt_status_searching), announce = true)
        val results = searchProvider.search(query, 20)
        showResults(results, checkedIndex = -1)
        if (results.isEmpty()) {
            setStatus(getString(R.string.yt_status_select), announce = true)
        } else {
            setStatus(getString(R.string.yt_status_results, results.size), announce = true)
        }
    }

    private suspend fun resolveAndShow(videoId: String) {
        setStatus(getString(R.string.yt_status_resolving), announce = true)
        val result = searchProvider.resolveVideo(videoId)
        if (result == null) {
            showError(getString(R.string.yt_error_extraction))
            return
        }
        showResults(listOf(result), checkedIndex = 0)
        setStatus(
            getString(R.string.yt_status_resolved, result.title.ifBlank { videoId }),
            announce = true
        )
    }

    private fun onDownloadClicked() {
        if (!YouTubeDownloadPrefs.isEnabled(this)) {
            applyDisabledState()
            return
        }
        val selected = lastResults.getOrNull(resultsList.checkedItemPosition)
        if (selected != null) {
            enqueueVideo(selected.videoId, selected.title, selected.artist)
            return
        }
        val raw = searchInput.text?.toString().orEmpty()
        when (val input = YouTubeInputParser.parse(raw)) {
            is YouTubeInput.Video -> enqueueVideo(input.videoId, null, null)
            is YouTubeInput.InvalidUrl -> {
                if (raw.isBlank()) {
                    setStatus(getString(R.string.yt_status_select), announce = true)
                } else {
                    setStatus(getString(R.string.yt_error_invalid_url), announce = true)
                }
            }
            // Escribió una búsqueda sin elegir resultado: buscamos para que pueda seleccionar.
            is YouTubeInput.Query -> submitInput(raw)
        }
    }

    private fun enqueueVideo(videoId: String, title: String?, artist: String?) {
        if (!YouTubeDownloadPrefs.isEnabled(this)) {
            applyDisabledState()
            return
        }
        requestNotificationPermissionIfNeeded()
        val qualities = AudioQuality.values()
        val quality = qualities.getOrElse(qualitySpinner.selectedItemPosition) {
            YouTubeDownloadPrefs.youtubeDownloadQuality
        }
        val intent = Intent(this, YouTubeDownloadService::class.java).apply {
            action = YouTubeDownloadService.ACTION_ENQUEUE
            putExtra(YouTubeDownloadService.EXTRA_URL, YouTubeInputParser.watchUrl(videoId))
            putExtra(YouTubeDownloadService.EXTRA_QUALITY, quality.name)
            if (!title.isNullOrBlank()) {
                putExtra(YouTubeDownloadService.EXTRA_TITLE, title)
            }
            if (!artist.isNullOrBlank()) {
                putExtra(YouTubeDownloadService.EXTRA_ARTIST, artist)
            }
        }
        ContextCompat.startForegroundService(this, intent)
        val label = title?.takeIf { it.isNotBlank() } ?: getString(R.string.yt_unknown_title)
        setStatus(getString(R.string.yt_status_enqueued, label), announce = true)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        try {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } catch (_: Exception) {
            // Si no se puede pedir el permiso, la descarga igual continúa.
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(intent(context))
        }

        fun intent(context: Context): Intent =
            Intent(context, YouTubeDownloadActivity::class.java)
    }
}
