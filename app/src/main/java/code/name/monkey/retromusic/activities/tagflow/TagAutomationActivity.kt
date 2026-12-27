package code.name.monkey.retromusic.activities.tagflow

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import code.name.monkey.appthemehelper.util.VersionUtils
import code.name.monkey.retromusic.R
import code.name.monkey.retromusic.activities.tageditor.TagWriter
import code.name.monkey.retromusic.databinding.ActivityTagAutomationBinding
import code.name.monkey.retromusic.extensions.colorButtons
import code.name.monkey.retromusic.extensions.showToast
import code.name.monkey.retromusic.model.AudioTagInfo
import code.name.monkey.retromusic.model.Song
import code.name.monkey.retromusic.repository.IdentifyRepository
import code.name.monkey.retromusic.repository.IdentifiedTrack
import code.name.monkey.retromusic.repository.PendingTagItem
import code.name.monkey.retromusic.repository.PendingTagQueueRepository
import code.name.monkey.retromusic.repository.SongRepository
import code.name.monkey.retromusic.service.tagflow.TagAutomationMode
import code.name.monkey.retromusic.service.tagflow.TagAutomationPlanner
import code.name.monkey.retromusic.service.tagflow.TagAutomationProposal
import code.name.monkey.retromusic.service.tagflow.TagBackupRepository
import code.name.monkey.retromusic.service.tagflow.TagSnapshot
import code.name.monkey.retromusic.service.tagflow.TagSnapshotCapture
import code.name.monkey.retromusic.service.tagflow.TagSnapshotStore
import code.name.monkey.retromusic.service.vault.VaultCryptoStore
import code.name.monkey.retromusic.util.IdentifyKeyProvider
import code.name.monkey.retromusic.util.MusicUtil
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.koin.android.ext.android.inject
import java.io.File

class TagAutomationActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTagAutomationBinding
    private val identifyRepository by inject<IdentifyRepository>()
    private val songRepository by inject<SongRepository>()
    private val identifyKeys by inject<IdentifyKeyProvider>()
    private val pendingTags by inject<PendingTagQueueRepository>()
    private val snapshotStore by inject<TagSnapshotStore>()
    private val tagBackupRepository by inject<TagBackupRepository>()
    private val adapter = AutomationAdapter()
    private var scanJob: Job? = null
    private var rows: List<AutomationRow> = emptyList()
    private var currentRowIndex = 0
    private var semiMode = false
    private var pendingSafPairs: List<Pair<Uri, File>> = emptyList()
    private var pendingSafProposals: List<TagAutomationProposal> = emptyList()
    private var previousUndoSnapshots: List<TagSnapshot> = emptyList()
    private lateinit var safLauncher: ActivityResultLauncher<IntentSenderRequest>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTagAutomationBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        adapter.onChoose = ::showCandidateDialog

        safLauncher = registerForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult()
        ) { result -> handleSafResult(result.resultCode) }

        binding.btnAutomatic.setOnClickListener {
            startScan(TagAutomationMode.AUTOMATIC)
        }
        binding.btnSemiAutomatic.setOnClickListener {
            startScan(TagAutomationMode.SEMI_AUTOMATIC)
        }
        binding.btnCancel.setOnClickListener {
            scanJob?.cancel()
            setScanning(false)
            binding.tvStatus.text = getString(R.string.tag_automation_cancelled)
        }
        binding.btnSkip.setOnClickListener { skipCurrentRow() }
        binding.btnUndo.setOnClickListener { confirmUndo() }
        updateUndoButton()
    }

    private fun startScan(mode: TagAutomationMode) {
        if (!ensureKeysConfigured()) return
        val threshold = readThreshold() ?: return
        semiMode = mode == TagAutomationMode.SEMI_AUTOMATIC
        scanJob?.cancel()
        rows = emptyList()
        currentRowIndex = 0
        adapter.submit(emptyList())
        updateCurrentRow()
        val includeTagged = binding.includeTagged.isChecked
        val filter = binding.filter.selectedItemPosition
        setScanning(true)
        scanJob = lifecycleScope.launch(Dispatchers.IO) {
            try {
                val songs = songRepository.songs()
                    .filterNot { isVault(it) }
                    .filter { matchesAutomationFilter(it, filter, includeTagged) }
                    .take(MAX_SCAN_SONGS)
                if (songs.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        setScanning(false)
                        binding.tvStatus.text = getString(R.string.tag_automation_no_songs)
                    }
                    return@launch
                }
                val scanned = mutableListOf<AutomationRow>()
                for ((index, song) in songs.withIndex()) {
                    if (!isActive) break
                    withContext(Dispatchers.Main) {
                        binding.tvStatus.text = getString(
                            R.string.tag_automation_scanning,
                            index + 1,
                            songs.size
                        )
                    }
                    val file = File(song.data)
                    val currentFields = TagSnapshotCapture.capture(file)?.standardValues().orEmpty()
                    val result = identifyRepository.identifyCandidates(file)
                    if (result.candidates.isEmpty()) {
                        pendingTags.enqueue(PendingTagItem.from(song, result.error))
                    }
                    scanned += AutomationRow(
                        song = song,
                        currentFields = currentFields,
                        candidates = result.candidates,
                        error = result.error
                    )
                    withContext(Dispatchers.Main) {
                        adapter.submit(scanned.toList())
                    }
                }
                val completed = scanned.toList()
                withContext(Dispatchers.Main) {
                    rows = completed
                    setScanning(false)
                    if (mode == TagAutomationMode.AUTOMATIC) {
                        showAutomaticResult(completed, threshold)
                    } else {
                        showSemiResult(completed)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    setScanning(false)
                    binding.tvStatus.text = getString(
                        R.string.tag_automation_error,
                        e.message ?: "?"
                    )
                }
            }
        }
    }

    private fun showAutomaticResult(scanRows: List<AutomationRow>, threshold: Float) {
        val proposals = buildProposals(scanRows, threshold)
        if (proposals.isEmpty()) {
            binding.tvStatus.text = getString(R.string.tag_automation_no_matches)
            return
        }
        binding.tvStatus.text = getString(R.string.tag_automation_found, proposals.size)
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.tag_automation_confirm_automatic, proposals.size))
            .setMessage(
                getString(R.string.tag_automation_confirm_message, threshold.toInt()) + "\n\n" +
                    proposals.take(5).joinToString("\n\n", transform = ::proposalPreview)
            )
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.tag_automation_apply) { _, _ ->
                applyProposals(proposals)
            }
            .show()
            .colorButtons()
    }

    private fun showSemiResult(scanRows: List<AutomationRow>) {
        val withCandidates = scanRows.count { it.candidates.isNotEmpty() }
        binding.tvStatus.text = getString(R.string.tag_automation_found, withCandidates)
        currentRowIndex = 0
        adapter.submit(scanRows)
        updateCurrentRow()
    }

    private fun skipCurrentRow() {
        if (!semiMode || rows.isEmpty()) return
        val index = currentRowIndex.coerceIn(rows.indices)
        rows = rows.filterIndexed { indexIt, _ -> indexIt != index }
        if (currentRowIndex >= rows.size) currentRowIndex = 0
        adapter.submit(rows)
        updateCurrentRow()
    }

    private fun updateCurrentRow() {
        if (!semiMode || rows.isEmpty()) {
            binding.tvCurrent.text = ""
            binding.tvProgress.text = ""
            binding.btnSkip.visibility = View.GONE
            return
        }
        val row = rows[currentRowIndex.coerceIn(rows.indices)]
        binding.tvCurrent.text = getString(
            R.string.tag_automation_current,
            row.song.title,
            row.song.artistName,
            row.song.albumName
        )
        binding.tvProgress.text = getString(
            R.string.tag_automation_progress,
            currentRowIndex + 1,
            rows.size
        )
        binding.btnSkip.visibility = View.VISIBLE
    }

    private fun buildProposals(
        scanRows: List<AutomationRow>,
        threshold: Float
    ): List<TagAutomationProposal> = scanRows.mapNotNull { row ->
        TagAutomationPlanner.proposal(
            songId = row.song.id,
            path = row.song.data,
            songTitle = row.song.title,
            songArtist = row.song.artistName,
            currentFields = row.currentFields,
            candidates = row.candidates,
            threshold = threshold
        )
    }

    private fun showCandidateDialog(row: AutomationRow) {
        if (row.candidates.isEmpty()) return
        val labels = row.candidates.map(::candidateLabel).toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.tag_automation_choose)
            .setItems(labels) { _, index ->
                val track = row.candidates[index]
                val proposal = TagAutomationPlanner.proposal(
                    songId = row.song.id,
                    path = row.song.data,
                    songTitle = row.song.title,
                    songArtist = row.song.artistName,
                    currentFields = row.currentFields,
                    candidates = listOf(track),
                    threshold = 0f
                )
                if (proposal == null) {
                    showToast(R.string.batch_tag_no_changes_detected, Toast.LENGTH_SHORT)
                } else {
                    confirmProposal(proposal)
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
            .colorButtons()
    }

    private fun proposalPreview(proposal: TagAutomationProposal): String {
        val row = rows.firstOrNull { it.song.id == proposal.songId }
        val changes = proposal.fields.map { (field, value) ->
            val previous = row?.currentFields?.get(field).orEmpty()
            val shownPrevious = previous.ifEmpty { getString(R.string.batch_tag_empty_value) }
            val shownValue = value.ifEmpty { getString(R.string.batch_tag_empty_value) }
            "${field.name}: $shownPrevious → $shownValue"
        }
        return proposal.songTitle + "\n    " + changes.joinToString("\n    ")
    }

    private fun confirmProposal(proposal: TagAutomationProposal) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.tag_automation_apply)
            .setMessage(
                getString(R.string.tag_automation_confirm_one, proposal.songTitle) + "\n" +
                    candidateLabel(proposal.track) + "\n" + proposalPreview(proposal)
            )
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.tag_automation_apply) { _, _ ->
                applyProposals(listOf(proposal))
            }
            .show()
            .colorButtons()
    }

    private fun applyProposals(proposals: List<TagAutomationProposal>) {
        if (proposals.isEmpty()) return
        lifecycleScope.launch {
            val previous = withContext(Dispatchers.IO) { snapshotStore.latest() }
            val snapshots = withContext(Dispatchers.IO) {
                val captured = mutableListOf<TagSnapshot>()
                for (proposal in proposals) {
                    val snapshot = TagSnapshotCapture.capture(File(proposal.path))
                        ?: return@withContext null
                    captured += snapshot
                }
                captured
            }
            if (snapshots == null) {
                showToast(R.string.tag_automation_backup_error, Toast.LENGTH_LONG)
                return@launch
            }
            previousUndoSnapshots = previous
            val saved = withContext(Dispatchers.IO) { snapshotStore.save(snapshots) }
            if (!saved) {
                showToast(R.string.tag_automation_backup_error, Toast.LENGTH_LONG)
                return@launch
            }
            if (VersionUtils.hasR()) {
                prepareSafApply(proposals)
            } else {
                applyDirect(proposals)
            }
        }
    }

    private suspend fun applyDirect(proposals: List<TagAutomationProposal>) {
        val result = withContext(Dispatchers.IO) {
            val successful = mutableListOf<TagAutomationProposal>()
            val failed = mutableListOf<TagAutomationProposal>()
            for (proposal in proposals) {
                if (isVault(proposal.path)) {
                    failed += proposal
                    continue
                }
                val info = AudioTagInfo(
                    filePaths = listOf(proposal.path),
                    fieldKeyValueMap = proposal.fields,
                    artworkInfo = null
                )
                if (TagWriter.writeTagsToFiles(this@TagAutomationActivity, info)) {
                    successful += proposal
                } else {
                    failed += proposal
                }
            }
            successful to failed
        }
        finishApplied(result.first, result.second)
    }

    private fun prepareSafApply(proposals: List<TagAutomationProposal>) {
        lifecycleScope.launch {
            val pairs = withContext(Dispatchers.IO) {
                val prepared = mutableListOf<Pair<Uri, File>>()
                for (proposal in proposals) {
                    val uri = MusicUtil.getSongFileUri(proposal.songId)
                    val info = AudioTagInfo(
                        filePaths = listOf(proposal.path),
                        fieldKeyValueMap = proposal.fields,
                        artworkInfo = null,
                        fileUris = listOf(uri)
                    )
                    val files = TagWriter.writeTagsToFilesR(this@TagAutomationActivity, info)
                    val cache = files.firstOrNull() ?: continue
                    prepared += uri to cache
                }
                prepared
            }
            if (pairs.size != proposals.size) {
                pairs.forEach { it.second.delete() }
                restorePreviousUndo()
                showToast(R.string.could_not_write_tags_to_file, Toast.LENGTH_LONG)
                return@launch
            }
            pendingSafPairs = pairs
            pendingSafProposals = proposals
            val request = MediaStore.createWriteRequest(
                contentResolver,
                pairs.map { it.first }
            )
            safLauncher.launch(IntentSenderRequest.Builder(request).build())
        }
    }

    private fun handleSafResult(resultCode: Int) {
        val pairs = pendingSafPairs
        val proposals = pendingSafProposals
        pendingSafPairs = emptyList()
        pendingSafProposals = emptyList()
        if (resultCode != Activity.RESULT_OK) {
            pairs.forEach { it.second.delete() }
            lifecycleScope.launch {
                restorePreviousUndo()
                withContext(Dispatchers.Main) {
                    showToast(R.string.tag_automation_saf_cancelled, Toast.LENGTH_LONG)
                }
            }
            return
        }
        var copiedAll = true
        for ((uri, file) in pairs) {
            val copied = try {
                contentResolver.openOutputStream(uri, "w")?.use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                    true
                } ?: false
            } catch (e: Exception) {
                false
            }
            copiedAll = copiedAll && copied
            file.delete()
        }
        if (!copiedAll) {
            showToast(R.string.could_not_write_tags_to_file, Toast.LENGTH_LONG)
            return
        }
        lifecycleScope.launch {
            TagWriter.scan(this@TagAutomationActivity, proposals.map { it.path })
            finishApplied(proposals, emptyList())
        }
    }

    private suspend fun finishApplied(
        successful: List<TagAutomationProposal>,
        failed: List<TagAutomationProposal>
    ) {
        if (successful.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                successful.forEach { pendingTags.remove(it.songId) }
            }
        }
        val successfulIds = successful.map { it.songId }.toSet()
        withContext(Dispatchers.Main) {
            rows = rows.filterNot { it.song.id in successfulIds }
            if (currentRowIndex >= rows.size) currentRowIndex = 0
            adapter.submit(rows)
            updateCurrentRow()
            binding.tvStatus.text = getString(
                R.string.tag_automation_applied,
                successful.size,
                failed.size
            )
            updateUndoButton()
            showToast(
                getString(R.string.tag_automation_applied, successful.size, failed.size),
                Toast.LENGTH_LONG
            )
        }
    }

    private suspend fun restorePreviousUndo() {
        withContext(Dispatchers.IO) {
            if (previousUndoSnapshots.isEmpty()) {
                snapshotStore.clear()
            } else {
                snapshotStore.save(previousUndoSnapshots)
            }
        }
        previousUndoSnapshots = emptyList()
        withContext(Dispatchers.Main) { updateUndoButton() }
    }

    private fun confirmUndo() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.tag_automation_undo)
            .setMessage(R.string.tag_automation_undo_confirm)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.batch_tag_undo_apply) { _, _ ->
                lifecycleScope.launch {
                    val reverted = withContext(Dispatchers.IO) {
                        tagBackupRepository.reloadUndoState()
                        tagBackupRepository.undoLastRestore(this@TagAutomationActivity)
                    }
                    withContext(Dispatchers.Main) {
                        if (reverted > 0) {
                            showToast(getString(R.string.tag_automation_undone, reverted), Toast.LENGTH_LONG)
                        } else {
                            showToast(R.string.tag_automation_undo_nothing, Toast.LENGTH_SHORT)
                        }
                        updateUndoButton()
                    }
                }
            }
            .show()
            .colorButtons()
    }

    private fun updateUndoButton() {
        lifecycleScope.launch {
            val count = withContext(Dispatchers.IO) { snapshotStore.count() }
            binding.btnUndo.isEnabled = count > 0
        }
    }

    private fun setScanning(value: Boolean) {
        binding.progress.visibility = if (value) View.VISIBLE else View.GONE
        binding.btnAutomatic.isEnabled = !value
        binding.btnSemiAutomatic.isEnabled = !value
        binding.btnCancel.isEnabled = value
    }

    private fun readThreshold(): Float? {
        val value = binding.etThreshold.text.toString().toFloatOrNull()
        if (value == null || value !in 0f..100f) {
            showToast(R.string.tag_automation_invalid_threshold, Toast.LENGTH_SHORT)
            return null
        }
        return value
    }

    private fun ensureKeysConfigured(): Boolean {
        if (identifyKeys.hasAppKey()) return true
        showKeyDialog()
        return false
    }

    private fun showKeyDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = resources.getDimensionPixelSize(R.dimen.pref_title_padding)
            setPadding(pad, pad, pad, pad)
        }
        val appInput = EditText(this).apply { hint = getString(R.string.tag_automation_app_key) }
        val userInput = EditText(this).apply { hint = getString(R.string.tag_automation_user_key) }
        appInput.setText(identifyKeys.appKey)
        userInput.setText(identifyKeys.userKey)
        container.addView(appInput)
        container.addView(userInput)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.tag_automation_configure)
            .setView(container)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                identifyKeys.appKey = appInput.text.toString()
                identifyKeys.userKey = userInput.text.toString()
                showToast(R.string.tag_automation_keys_saved, Toast.LENGTH_SHORT)
            }
            .show()
            .colorButtons()
    }

    private fun candidateLabel(track: IdentifiedTrack): String = getString(
        R.string.tag_automation_candidate,
        track.score.toInt(),
        track.title ?: "?",
        track.artist ?: "?"
    )

    private fun matchesAutomationFilter(
        song: Song,
        filter: Int,
        includeTagged: Boolean
    ): Boolean = when (filter) {
        1 -> !hasCover(song)
        2 -> isMissingMetadata(song)
        else -> includeTagged || isMissingMetadata(song)
    }

    private fun hasCover(song: Song): Boolean = try {
        AudioFileIO.read(File(song.data)).tag?.firstArtwork != null
    } catch (e: Exception) {
        false
    }

    private fun isMissingMetadata(song: Song): Boolean {
        fun incomplete(value: String) = value.isBlank() ||
            value.trim().equals("unknown", ignoreCase = true) ||
            value.trim().equals("<unknown>", ignoreCase = true)
        return incomplete(song.title) || incomplete(song.artistName) || incomplete(song.albumName)
    }

    private fun isVault(song: Song): Boolean = isVault(song.data)

    private fun isVault(path: String): Boolean = try {
        VaultCryptoStore.isVaultFile(applicationContext, File(path))
    } catch (e: Exception) {
        false
    }

    override fun onDestroy() {
        scanJob?.cancel()
        pendingSafPairs.forEach { it.second.delete() }
        super.onDestroy()
    }

    private inner class AutomationAdapter : RecyclerView.Adapter<AutomationAdapter.ViewHolder>() {
        private val items = mutableListOf<AutomationRow>()
        var onChoose: ((AutomationRow) -> Unit)? = null

        fun submit(newItems: List<AutomationRow>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
            ViewHolder(
                LayoutInflater.from(parent.context).inflate(
                    R.layout.item_tag_automation,
                    parent,
                    false
                )
            )

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val row = items[position]
            holder.title.text = row.song.title
            val best = row.candidates.firstOrNull()
            holder.detail.text = if (best != null) {
                getString(
                    R.string.tag_automation_row_detail,
                    candidateLabel(best),
                    row.error.orEmpty()
                )
            } else {
                getString(R.string.tag_automation_no_candidates)
            }
            holder.btnChoose.visibility = if (semiMode && row.candidates.isNotEmpty()) {
                View.VISIBLE
            } else {
                View.GONE
            }
            holder.btnChoose.setOnClickListener { onChoose?.invoke(row) }
        }

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val title: TextView = view.findViewById(R.id.title)
            val detail: TextView = view.findViewById(R.id.detail)
            val btnChoose: MaterialButton = view.findViewById(R.id.btnChoose)
        }
    }

    private companion object {
        const val MAX_SCAN_SONGS = 100
    }
}

private data class AutomationRow(
    val song: Song,
    val currentFields: Map<FieldKey, String>,
    val candidates: List<IdentifiedTrack>,
    val error: String?
)
