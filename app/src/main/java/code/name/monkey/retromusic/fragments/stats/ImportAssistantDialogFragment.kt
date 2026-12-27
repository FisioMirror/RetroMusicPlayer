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
 */
package code.name.monkey.retromusic.fragments.stats

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatDialogFragment
import code.name.monkey.retromusic.R
import code.name.monkey.retromusic.databinding.FragmentImportAssistantBinding
import code.name.monkey.retromusic.extensions.colorButtons
import code.name.monkey.retromusic.extensions.showToast
import code.name.monkey.retromusic.repository.SongRepository
import code.name.monkey.retromusic.service.staging.ImportAssistant
import code.name.monkey.retromusic.service.staging.StagingAssetDraft
import code.name.monkey.retromusic.service.staging.StagingDraftState
import code.name.monkey.retromusic.service.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * N3 — Hoja de importación asistida.
 *
 * Muestra los borradores de [StagingAssetDraft] pendientes con:
 * - Título limpio y artista/álbum (si se detectaron)
 * - Checkbox para seleccionar cuáles importar
 * - Indicador de duplicados (no seleccionables por defecto)
 * - Radio buttons para elegir destino (baúl privado o biblioteca general)
 * - Botón "Importar seleccionados" y "Descartar todo"
 */
class ImportAssistantDialogFragment : AppCompatDialogFragment() {

    private val assistant by inject<ImportAssistant>()
    private val vaultRepository by inject<VaultRepository>()
    private val songRepository by inject<SongRepository>()

    private var _binding: FragmentImportAssistantBinding? = null
    private val binding get() = _binding!!

    private val drafts = mutableListOf<StagingAssetDraft>()
    private val selected = mutableSetOf<Int>()

    /** Destino seleccionado: "vault" o "library". */
    private var destination = "vault"

    override fun onCreateDialog(savedInstanceState: Bundle?): androidx.appcompat.app.AlertDialog {
        val builder = androidx.appcompat.app.AlertDialog.Builder(requireContext())
        builder.setTitle(R.string.import_assistant_title)
        builder.setView(LayoutInflater.from(requireContext()).inflate(
            R.layout.fragment_import_assistant, null, false
        ))
        builder.setPositiveButton(R.string.import_selected) { _, _ ->
            confirmSelected()
        }
        builder.setNegativeButton(R.string.action_cancel) { _, _ ->
            discardAll()
        }
        return builder.create()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentImportAssistantBinding.bind(view)

        // Cargar borradores pendientes
        val uriStrings = requireArguments().getStringArrayList("uris") ?: emptyList()
        val uris = uriStrings.map { Uri.parse(it) }
        lifecycleScope.launch {
            val pendingDrafts = assistant.prepareUris(uris)
            drafts.addAll(pendingDrafts.filter { it.state == StagingDraftState.PENDING || it.state == StagingDraftState.DUPLICATE })
            refreshList()
        }

        binding.btnSelectAll.setOnClickListener {
            selected.clear()
            drafts.indices.forEach { i ->
                if (drafts[i].state != StagingDraftState.DUPLICATE) {
                    selected.add(i)
                }
            }
            refreshList()
        }

        binding.btnDeselectAll.setOnClickListener {
            selected.clear()
            refreshList()
        }

        // Radio group para elegir destino
        binding.radioDestination.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.rb_dest_vault -> destination = "vault"
                R.id.rb_dest_library -> destination = "library"
            }
        }
    }

    private fun refreshList() {
        val container = binding.draftsContainer
        container.removeAllViews()

        for (i in drafts.indices) {
            val draft = drafts[i]
            val isDuplicate = draft.state == StagingDraftState.DUPLICATE
            val isSelected = selected.contains(i)

            val row = LayoutInflater.from(requireContext()).inflate(
                R.layout.item_import_draft, container, false
            )
            row.itemTitle.text = draft.cleanedTitle ?: draft.rawTitle
            row.itemSubtitle.text = buildSubtitle(draft)
            row.itemCheckbox.isChecked = isSelected && !isDuplicate
            row.itemCheckbox.isEnabled = !isDuplicate
            row.itemCheckbox.tag = i
            row.itemCheckbox.setOnCheckedChangeListener { _, checked ->
                if (checked && !isDuplicate) {
                    selected.add(i)
                } else {
                    selected.remove(i)
                }
            }

            // Color del título si es duplicado
            if (isDuplicate) {
                row.itemTitle.setTextColor(
                    requireContext().getColor(android.R.color.holo_red_light)
                )
            }

            container.addView(row)
        }

        // Actualizar estado del botón positivo
        val hasSelection = selected.any { i -> drafts[i].state != StagingDraftState.DUPLICATE }
        val dialog = (dialog as androidx.appcompat.app.AlertDialog?)
        dialog?.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)?.isEnabled = hasSelection
    }

    private fun buildSubtitle(draft: StagingAssetDraft): String {
        val parts = mutableListOf<String>()
        if (draft.sizeBytes > 0) {
            parts.add("${draft.sizeBytes / 1024} KB")
        }
        if (draft.durationMs > 0) {
            parts.add("${draft.durationMs / 1000} s")
        }
        if (draft.mimeType != null) {
            parts.add(draft.mimeType)
        }
        if (draft.state == StagingDraftState.DUPLICATE) {
            parts.add(getString(R.string.import_duplicate))
        }
        return parts.joinToString(" · ")
    }

    private fun confirmSelected() {
        val toImport = selected.filter { i -> drafts[i].state != StagingDraftState.DUPLICATE }
            .map { drafts[it] }

        if (toImport.isEmpty()) {
            showToast(getString(R.string.import_nothing_selected), android.widget.Toast.LENGTH_SHORT)
            return
        }

        // Guardar cada ítem según el destino elegido
        lifecycleScope.launch {
            for (draft in toImport) {
                when (destination) {
                    "vault" -> {
                        // Guardar en el baúl privado
                        val uri = Uri.parse(draft.sourceUri)
                        vaultRepository.addToVault(uri, deleteOriginal = false)
                    }
                    "library" -> {
                        // Guardar en la biblioteca general
                        val songEntity = code.name.monkey.retromusic.db.SongEntity(
                            songPrimaryKey = 0L,
                            playlistCreatorId = 0L,
                            id = 0L,
                            title = draft.cleanedTitle ?: draft.rawTitle,
                            trackNumber = 0,
                            year = 0,
                            durationMs = draft.durationMs,
                            data = draft.sourceUri,
                            dateModified = draft.createdAt,
                            albumId = 0L,
                            albumName = draft.cleanedAlbum ?: "",
                            artistId = 0L,
                            artistName = draft.cleanedArtist ?: "",
                            composer = null,
                            albumArtist = null
                        )
                        songRepository.insertSongs(listOf(songEntity))
                    }
                }
            }

            dismiss()
        }
    }

    private fun discardAll() {
        drafts.forEach { it.asDiscarded() }
        dismiss()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        /** Crea una instancia con la lista de URIs a importar. */
        fun newInstance(uris: List<String>): ImportAssistantDialogFragment {
            val fragment = ImportAssistantDialogFragment()
            val args = Bundle()
            args.putStringArrayList("uris", ArrayList(uris))
            fragment.arguments = args
            return fragment
        }
    }
}