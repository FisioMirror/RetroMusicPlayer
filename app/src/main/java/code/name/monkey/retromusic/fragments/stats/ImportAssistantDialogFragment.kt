/*
 * Copyright (c) 2026 RetroMusicPlayer contributors.
 *
 * Licensed under the GNU General Public License v3
 *
 * This is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package code.name.monkey.retromusic.fragments.stats

import android.app.Dialog
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import android.view.View
import android.widget.CheckBox
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.lifecycle.lifecycleScope
import code.name.monkey.retromusic.R
import code.name.monkey.retromusic.databinding.FragmentImportAssistantBinding
import code.name.monkey.retromusic.extensions.showToast
import code.name.monkey.retromusic.repository.LibraryImportRepository
import code.name.monkey.retromusic.repository.LibraryImportStatus
import code.name.monkey.retromusic.service.staging.ImportAssistant
import code.name.monkey.retromusic.service.staging.StagingAssetDraft
import code.name.monkey.retromusic.service.staging.StagingDraftState
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/** Revisión y confirmación de importaciones antes de copiar audio al baúl o a la biblioteca. */
class ImportAssistantDialogFragment : AppCompatDialogFragment() {

    private val assistant by inject<ImportAssistant>()
    private val vaultRepository by inject<VaultRepository>()
    private val libraryImportRepository by inject<LibraryImportRepository>()

    private var _binding: FragmentImportAssistantBinding? = null
    private val binding get() = _binding!!
    private var drafts = listOf<StagingAssetDraft>()
    private val selectedIndices = mutableSetOf<Int>()
    private var busy = false

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        _binding = FragmentImportAssistantBinding.inflate(layoutInflater)
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.import_assistant_title)
            .setView(binding.root)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.import_selected, null)
            .create()
    }

    override fun onStart() {
        super.onStart()
        val b = _binding ?: return
        b.rbDestVault.isChecked = true
        b.btnSelectAll.setOnClickListener {
            selectedIndices.clear()
            drafts.forEachIndexed { index, draft ->
                if (draft.state == StagingDraftState.PENDING && !draft.validationFailed) {
                    selectedIndices.add(index)
                }
            }
            renderDrafts()
        }
        b.btnDeselectAll.setOnClickListener {
            selectedIndices.clear()
            renderDrafts()
        }
        (dialog as? AlertDialog)?.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            importSelected()
        }
        updatePositiveButton()
        loadDrafts()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun loadDrafts() {
        val uris = arguments?.getStringArray(ARG_URIS).orEmpty().map { Uri.parse(it) }
        if (uris.isEmpty()) {
            dismiss()
            return
        }
        busy = true
        setBusyMessage(getString(R.string.import_loading))
        lifecycleScope.launch {
            try {
                drafts = withContext(Dispatchers.IO) {
                    assistant.prepareUris(uris).map { draft ->
                        if (draft.validationFailed || draft.state == StagingDraftState.DUPLICATE) {
                            draft
                        } else {
                            libraryImportRepository.findDuplicate(draft)
                                ?.let { duplicateId -> draft.asDuplicateOf(duplicateId) }
                                ?: draft
                        }
                    }
                }
                selectedIndices.clear()
                busy = false
                renderDrafts()
                setBusyMessage(getString(R.string.import_ready, drafts.size))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                busy = false
                setBusyMessage(getString(R.string.import_failed))
                if (isAdded) showToast(getString(R.string.import_failed))
            }
        }
    }

    private fun renderDrafts() {
        val b = _binding ?: return
        b.draftsContainer.removeAllViews()
        drafts.forEachIndexed { index, draft ->
            val row = layoutInflater.inflate(R.layout.item_import_draft, b.draftsContainer, false)
            val checkBox = row.findViewById<CheckBox>(R.id.item_checkbox)
            val title = row.findViewById<TextView>(R.id.item_title)
            val subtitle = row.findViewById<TextView>(R.id.item_subtitle)
            val selectable = draft.state == StagingDraftState.PENDING && !draft.validationFailed
            title.text = draft.cleanedTitle ?: draft.rawTitle
            subtitle.text = when {
                draft.validationFailed -> getString(R.string.import_read_error)
                draft.state == StagingDraftState.DUPLICATE -> getString(R.string.import_duplicate)
                else -> Formatter.formatShortFileSize(requireContext(), draft.sizeBytes)
            }
            checkBox.isEnabled = selectable
            checkBox.isChecked = index in selectedIndices
            checkBox.setOnCheckedChangeListener { _, checked ->
                if (checked) selectedIndices.add(index) else selectedIndices.remove(index)
                updatePositiveButton()
            }
            b.draftsContainer.addView(row)
        }
        updatePositiveButton()
    }

    private fun importSelected() {
        val chosen = selectedIndices.map { drafts[it] }
            .filter { it.state == StagingDraftState.PENDING && !it.validationFailed }
        if (chosen.isEmpty()) {
            showToast(getString(R.string.import_nothing_selected))
            return
        }
        val libraryDestination = binding.radioDestination.checkedRadioButtonId ==
            R.id.rb_dest_library
        busy = true
        setBusyMessage(getString(R.string.import_importing))
        updatePositiveButton()
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                var imported = 0
                var duplicates = 0
                var failed = 0
                chosen.forEach { draft ->
                    try {
                        if (libraryDestination) {
                            when (libraryImportRepository.importToLibrary(draft).status) {
                                LibraryImportStatus.IMPORTED -> imported++
                                LibraryImportStatus.DUPLICATE -> duplicates++
                                LibraryImportStatus.FAILED -> failed++
                            }
                        } else {
                            val existing = vaultRepository.findBySha256(draft.sha256)
                            if (existing != null) {
                                duplicates++
                            } else if (vaultRepository.addToVault(
                                    Uri.parse(draft.sourceUri),
                                    deleteOriginal = false
                                ) != null
                            ) {
                                imported++
                            } else {
                                failed++
                            }
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        failed++
                    }
                }
                ImportOutcome(imported, duplicates, failed)
            }
            if (!isAdded) return@launch
            if (outcome.imported > 0) {
                val result = Bundle().apply {
                    putInt(RESULT_VAULT_COUNT, if (libraryDestination) 0 else outcome.imported)
                    putInt(RESULT_LIBRARY_COUNT, if (libraryDestination) outcome.imported else 0)
                }
                parentFragmentManager.setFragmentResult(REQUEST_KEY, result)
                showToast(
                    getString(
                        R.string.import_result,
                        outcome.imported,
                        outcome.duplicates,
                        outcome.failed
                    )
                )
                dismiss()
            } else {
                busy = false
                setBusyMessage(getString(R.string.import_failed))
                showToast(getString(R.string.import_failed))
            }
        }
    }

    private fun setBusyMessage(message: String) {
        val b = _binding ?: return
        b.importProgress.visibility = if (busy) View.VISIBLE else View.GONE
        b.importStatus.text = message
        updatePositiveButton()
    }

    private fun updatePositiveButton() {
        val button = (dialog as? AlertDialog)?.getButton(AlertDialog.BUTTON_POSITIVE) ?: return
        button.isEnabled = !busy && selectedIndices.isNotEmpty()
    }

    private data class ImportOutcome(
        val imported: Int,
        val duplicates: Int,
        val failed: Int
    )

    companion object {
        const val REQUEST_KEY = "import_assistant_result"
        const val RESULT_VAULT_COUNT = "vault_count"
        const val RESULT_LIBRARY_COUNT = "library_count"
        private const val ARG_URIS = "uris"
        private const val TAG = "ImportAssistantDialog"

        fun newInstance(uris: List<Uri>) = ImportAssistantDialogFragment().apply {
            arguments = Bundle().apply {
                putStringArray(ARG_URIS, uris.map { it.toString() }.toTypedArray())
            }
        }

        fun show(fragment: androidx.fragment.app.Fragment, uris: List<Uri>) {
            newInstance(uris).show(fragment.parentFragmentManager, TAG)
        }
    }
}
