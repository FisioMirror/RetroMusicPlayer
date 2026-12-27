/*
 * Copyright (c) 2020 Hemanth Savarla.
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
 */
package code.name.monkey.retromusic.dialogs

import android.app.Dialog
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import code.name.monkey.retromusic.R
import code.name.monkey.retromusic.databinding.DialogSleepTimerBinding
import code.name.monkey.retromusic.extensions.addAccentColor
import code.name.monkey.retromusic.extensions.materialDialog
import code.name.monkey.retromusic.helper.MusicPlayerRemote
import code.name.monkey.retromusic.service.sleep.SleepTimerController
import code.name.monkey.retromusic.util.MusicUtil
import code.name.monkey.retromusic.util.PreferenceUtil
import com.google.android.material.chip.Chip
import java.util.Date

/**
 * Temporizador de apagado.
 *
 * N7: atajos rápidos (10–90 min y "al terminar la canción"), hora estimada de apagado,
 * fundido gradual opcional, prórroga de +10 min y cancelación confiable mientras corre.
 */
class SleepTimerDialog : DialogFragment() {

    private var seekArcProgress: Int = 0
    private var timerUpdater: CountDownTimer? = null
    private lateinit var dialog: AlertDialog

    private var _binding: DialogSleepTimerBinding? = null
    private val binding get() = _binding!!

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        _binding = DialogSleepTimerBinding.inflate(layoutInflater)
        val ctx = requireContext()

        binding.shouldFinishLastSong.apply {
            addAccentColor()
            isChecked = PreferenceUtil.isSleepTimerFinishMusic
            setOnCheckedChangeListener { _, checked ->
                // Terminar la canción y fundido son excluyentes: el cierre llega al final natural.
                binding.fadeOut.isEnabled = !checked
                updateTimeDisplayTime()
            }
        }
        binding.fadeOut.apply {
            addAccentColor()
            isChecked = SleepTimerController.isFadeEnabled(ctx)
            isEnabled = !binding.shouldFinishLastSong.isChecked
            text = getString(R.string.sleep_timer_fade_out_seconds, SleepTimerController.fadeSeconds(ctx))
        }
        binding.seekBar.apply {
            addAccentColor()
            seekArcProgress = PreferenceUtil.lastSleepTimerValue.coerceIn(1, max)
            progress = seekArcProgress
        }
        updateTimeDisplayTime()
        setupPresets()

        binding.seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, i: Int, fromUser: Boolean) {
                if (i < 1) {
                    seekBar.progress = 1
                    return
                }
                seekArcProgress = i
                if (fromUser) binding.presets.clearCheck()
                updateTimeDisplayTime()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) {}

            override fun onStopTrackingTouch(seekBar: SeekBar) {
                PreferenceUtil.lastSleepTimerValue = seekArcProgress
            }
        })

        materialDialog(R.string.action_sleep_timer).apply {
            if (SleepTimerController.isActive(ctx)) {
                showRunningState(true)
                setPositiveButton(android.R.string.ok, null)
                setNegativeButton(R.string.action_cancel) { _, _ ->
                    SleepTimerController.cancel(ctx)
                    MusicPlayerRemote.musicService?.pendingQuit = false
                    Toast.makeText(ctx, R.string.sleep_timer_canceled, Toast.LENGTH_SHORT).show()
                }
                setNeutralButton(R.string.sleep_timer_extend, null)
            } else {
                showRunningState(false)
                setPositiveButton(R.string.action_set) { _, _ -> schedule(seekArcProgress) }
            }
            setView(binding.root)
            dialog = create()
        }
        dialog.setOnShowListener {
            // Neutral sin cerrar el diálogo: se puede prorrogar varias veces seguidas.
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener {
                SleepTimerController.extend(ctx, EXTEND_MINUTES)
                Toast.makeText(
                    ctx, getString(R.string.sleep_timer_extended, EXTEND_MINUTES), Toast.LENGTH_SHORT
                ).show()
                startCountdown()
            }
        }
        return dialog
    }

    private fun setupPresets() {
        val group = binding.presets
        SleepTimerController.PRESETS_MINUTES.forEach { minutes ->
            val chip = Chip(requireContext()).apply {
                text = getString(R.string.sleep_timer_preset_minutes, minutes)
                isCheckable = true
                isChecked = minutes == seekArcProgress
                setOnClickListener {
                    seekArcProgress = minutes
                    binding.seekBar.progress = minutes
                    PreferenceUtil.lastSleepTimerValue = minutes
                    updateTimeDisplayTime()
                }
            }
            group.addView(chip)
        }
        // Atajo: apagar exactamente cuando termine la canción actual (sin alarma).
        val service = MusicPlayerRemote.musicService
        if (service != null && MusicPlayerRemote.isPlaying) {
            group.addView(Chip(requireContext()).apply {
                text = getString(R.string.sleep_timer_preset_end_of_song)
                isCheckable = false
                setOnClickListener {
                    service.pendingQuit = true
                    Toast.makeText(
                        requireContext(), R.string.sleep_timer_end_of_song_set, Toast.LENGTH_SHORT
                    ).show()
                    dismiss()
                }
            })
        }
    }

    private fun schedule(minutes: Int) {
        val ctx = requireContext()
        val finish = binding.shouldFinishLastSong.isChecked
        val fade = binding.fadeOut.isChecked && !finish
        PreferenceUtil.isSleepTimerFinishMusic = finish
        PreferenceUtil.lastSleepTimerValue = minutes
        SleepTimerController.setFadeEnabled(ctx, binding.fadeOut.isChecked)
        when (SleepTimerController.schedule(ctx, minutes, finish, fade)) {
            SleepTimerController.ScheduleResult.SCHEDULED -> Toast.makeText(
                ctx, ctx.resources.getString(R.string.sleep_timer_set, minutes), Toast.LENGTH_SHORT
            ).show()

            SleepTimerController.ScheduleResult.NEEDS_PERMISSION -> {
                Toast.makeText(ctx, R.string.sleep_timer_no_permission, Toast.LENGTH_SHORT).show()
                runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) }
            }
        }
    }

    private fun showRunningState(running: Boolean) {
        binding.seekBar.isVisible = !running
        binding.presetsScroll.isVisible = !running
        binding.shouldFinishLastSong.isVisible = !running
        binding.fadeOut.isVisible = !running
        if (running) startCountdown()
    }

    private fun startCountdown() {
        timerUpdater?.cancel()
        val ctx = requireContext()
        val remaining = SleepTimerController.remainingMs(ctx)
        updateRunningHint(remaining)
        timerUpdater = object : CountDownTimer(remaining, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                _binding ?: return
                binding.timerDisplay.text = MusicUtil.getReadableDurationString(millisUntilFinished)
            }

            override fun onFinish() {
                _binding ?: return
                binding.timerDisplay.text = MusicUtil.getReadableDurationString(0)
            }
        }.start()
    }

    private fun updateRunningHint(remainingMs: Long) {
        val at = DateFormat.getTimeFormat(requireContext())
            .format(Date(System.currentTimeMillis() + remainingMs))
        binding.timerHint.text = getString(R.string.sleep_timer_stops_at, at)
    }

    private fun updateTimeDisplayTime() {
        _binding ?: return
        binding.timerDisplay.text = getString(R.string.sleep_timer_preset_minutes, seekArcProgress)
        val at = DateFormat.getTimeFormat(requireContext())
            .format(Date(System.currentTimeMillis() + seekArcProgress * 60_000L))
        binding.timerHint.text = if (binding.shouldFinishLastSong.isChecked) {
            getString(R.string.sleep_timer_stops_after_song_at, at)
        } else {
            getString(R.string.sleep_timer_stops_at, at)
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        timerUpdater?.cancel()
        _binding = null
    }

    companion object {
        private const val EXTEND_MINUTES = 10
    }
}
