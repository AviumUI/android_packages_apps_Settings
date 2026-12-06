/*
 * Copyright (C) 2025-2026 The AviumUI Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.media

import android.content.res.ColorStateList
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.android.settings.R
import com.android.settingslib.widget.theme.R as ThemeR
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.Slider
import com.google.android.material.slider.TickVisibilityMode
import kotlin.math.roundToInt

/**
 * RecyclerView adapter displaying Android 16 SystemUI-style per-app volume sliders.
 */
class AppVolumeAdapter(
    private val listener: Listener,
) : ListAdapter<AppVolumeItem, AppVolumeAdapter.ViewHolder>(DiffCallback) {

    interface Listener {
        fun onVolumeChanged(packageName: String, volumePercent: Int, unmutedFromDrag: Boolean)
        fun onMuteToggled(item: AppVolumeItem)
        fun onDragStateChanged(packageName: String, isDragging: Boolean)
    }

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long =
        getItem(position).packageName.hashCode().toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.app_volume_item, parent, false)
        return ViewHolder(view, listener)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_STATE_ONLY)) {
            holder.bindState(getItem(position))
        } else {
            holder.bind(getItem(position))
        }
    }

    class ViewHolder(
        itemView: View,
        private val listener: Listener,
    ) : RecyclerView.ViewHolder(itemView) {

        private val appIcon: ImageView = itemView.findViewById(R.id.app_icon)
        private val appName: TextView = itemView.findViewById(R.id.app_name)
        private val statusText: TextView = itemView.findViewById(R.id.app_status_text)
        private val percentText: TextView = itemView.findViewById(R.id.app_volume_percent)
        private val muteButton: ImageButton = itemView.findViewById(R.id.app_mute_button)
        private val slider: Slider = itemView.findViewById(R.id.app_volume_slider)

        private var boundItem: AppVolumeItem? = null
        private var isBinding = false
        private var lastBoundaryPercent = -1
        private var lastIconRes = 0
        private var lastMuteBgRes = 0
        private var lastSliderMuted: Boolean? = null

        init {
            configureSystemUiSlider()
            muteButton.setOnClickListener {
                val item = boundItem ?: return@setOnClickListener
                it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                listener.onMuteToggled(item)
            }
        }

        private fun configureSystemUiSlider() {
            val res = itemView.resources
            val context = itemView.context

            slider.valueFrom = AppVolumeItem.MIN_VOLUME_PERCENT.toFloat()
            slider.valueTo = AppVolumeItem.MAX_VOLUME_PERCENT.toFloat()
            slider.stepSize = 1f
            slider.tickVisibilityMode = TickVisibilityMode.TICK_VISIBILITY_HIDDEN
            slider.labelBehavior = LabelFormatter.LABEL_GONE

            // Match SystemUI Android 16 VolumeSliderDimensions.Defaults & VolumeDialogSliderTrack
            slider.trackHeight =
                res.getDimensionPixelSize(R.dimen.app_volume_slider_track_height)
            slider.trackCornerSize =
                res.getDimensionPixelSize(R.dimen.app_volume_slider_track_corner_size)
            slider.trackInsideCornerSize =
                res.getDimensionPixelSize(R.dimen.app_volume_slider_track_inside_corner_size)
            slider.trackStopIndicatorSize = 0
            slider.thumbWidth =
                res.getDimensionPixelSize(R.dimen.app_volume_slider_thumb_width)
            slider.thumbHeight =
                res.getDimensionPixelSize(R.dimen.app_volume_slider_thumb_height)
            slider.thumbElevation = 0f
            slider.thumbStrokeWidth = 0f
            slider.thumbTrackGapSize =
                res.getDimensionPixelSize(R.dimen.app_volume_slider_thumb_track_gap_size)

            slider.trackInactiveTintList = ColorStateList.valueOf(
                context.getColor(ThemeR.color.settingslib_materialColorSurfaceContainerHigh)
            )

            slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) {
                    val item = boundItem ?: return
                    lastBoundaryPercent = item.volumePercent
                    listener.onDragStateChanged(item.packageName, true)
                }

                override fun onStopTrackingTouch(slider: Slider) {
                    val item = boundItem ?: return
                    listener.onDragStateChanged(item.packageName, false)
                }
            })

            slider.addOnChangeListener(Slider.OnChangeListener { view, value, fromUser ->
                if (!fromUser || isBinding) return@OnChangeListener
                val item = boundItem ?: return@OnChangeListener
                val percent = value.roundToInt().coerceIn(
                    AppVolumeItem.MIN_VOLUME_PERCENT,
                    AppVolumeItem.MAX_VOLUME_PERCENT,
                )

                val hitBoundary = (percent == AppVolumeItem.MIN_VOLUME_PERCENT ||
                    percent == AppVolumeItem.MAX_VOLUME_PERCENT) &&
                    percent != lastBoundaryPercent
                if (hitBoundary) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                lastBoundaryPercent = percent

                val unmutedFromDrag = item.isMuted && percent > 0
                val updated = item.copy(
                    volumePercent = percent,
                    isMuted = if (unmutedFromDrag) false else item.isMuted,
                )
                boundItem = updated
                updateVisualState(updated, syncSliderValue = false)
                listener.onVolumeChanged(updated.packageName, percent, unmutedFromDrag)
            })
        }

        fun bind(item: AppVolumeItem) {
            boundItem = item
            appName.text = item.label
            appIcon.setImageDrawable(item.icon)
            slider.contentDescription = itemView.context.getString(
                R.string.app_volume_slider_cd,
                item.label,
            )
            bindState(item)
        }

        fun bindState(item: AppVolumeItem) {
            boundItem = item
            updateVisualState(item, syncSliderValue = true)
        }

        private fun updateVisualState(item: AppVolumeItem, syncSliderValue: Boolean) {
            val context = itemView.context
            val primaryColor = context.getColor(ThemeR.color.settingslib_materialColorPrimary)
            val onPrimaryColor = context.getColor(ThemeR.color.settingslib_materialColorOnPrimary)
            val onSurfaceColor = context.getColor(ThemeR.color.settingslib_materialColorOnSurface)
            val mutedTextColor =
                context.getColor(ThemeR.color.settingslib_materialColorOnSurfaceVariant)
            val outlineColor = context.getColor(ThemeR.color.settingslib_materialColorOutline)
            val outlineVariantColor =
                context.getColor(ThemeR.color.settingslib_materialColorOutlineVariant)

            // Only show status tag when paused to keep active sliders clean like SystemUI
            if (item.isActive) {
                statusText.visibility = View.GONE
            } else {
                statusText.text = context.getString(R.string.app_volume_status_paused)
                statusText.visibility = View.VISIBLE
            }

            // Percentage / muted label
            val formattedPercent = AppVolumeItem.formatPercent(item.volumePercent)
            if (item.isMuted) {
                percentText.text = context.getString(R.string.app_volume_muted)
                percentText.setTextColor(mutedTextColor)
            } else {
                percentText.text = formattedPercent
                percentText.setTextColor(
                    if (item.volumePercent == 0) mutedTextColor else primaryColor
                )
            }

            // SystemUI-style 40dp rounded-square mute toggle button
            val effectivelyMuted = item.isEffectivelyMuted
            val iconRes = when {
                effectivelyMuted -> R.drawable.ic_app_volume_muted
                item.volumePercent < 50 -> R.drawable.ic_app_volume_low
                else -> R.drawable.ic_app_volume_unmuted
            }
            if (iconRes != lastIconRes) {
                lastIconRes = iconRes
                muteButton.setImageResource(iconRes)
            }
            val muteBgRes = if (effectivelyMuted) {
                R.drawable.app_volume_mute_button_muted_bg
            } else {
                R.drawable.app_volume_mute_button_bg
            }
            if (muteBgRes != lastMuteBgRes) {
                lastMuteBgRes = muteBgRes
                muteButton.setBackgroundResource(muteBgRes)
            }
            ImageViewCompat.setImageTintList(
                muteButton,
                ColorStateList.valueOf(if (effectivelyMuted) onPrimaryColor else onSurfaceColor),
            )
            muteButton.contentDescription = context.getString(
                if (effectivelyMuted) R.string.app_volume_unmute_cd else R.string.app_volume_mute_cd,
                item.label,
            )

            // Update slider active track / thumb tone for muted vs active state
            if (lastSliderMuted != item.isMuted) {
                lastSliderMuted = item.isMuted
                val activeColor = if (item.isMuted) outlineVariantColor else primaryColor
                val thumbColor = if (item.isMuted) outlineColor else primaryColor
                slider.trackActiveTintList = ColorStateList.valueOf(activeColor)
                slider.thumbTintList = ColorStateList.valueOf(thumbColor)
            }

            appIcon.alpha = if (item.isMuted) 0.55f else 1.0f
            slider.stateDescription = if (item.isMuted) {
                context.getString(R.string.app_volume_muted)
            } else {
                formattedPercent
            }

            if (syncSliderValue) {
                val targetValue = item.volumePercent.toFloat()
                if (slider.value != targetValue) {
                    isBinding = true
                    slider.value = targetValue
                    isBinding = false
                }
            }
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<AppVolumeItem>() {
        override fun areItemsTheSame(oldItem: AppVolumeItem, newItem: AppVolumeItem): Boolean =
            oldItem.packageName == newItem.packageName

        override fun areContentsTheSame(oldItem: AppVolumeItem, newItem: AppVolumeItem): Boolean =
            oldItem.packageName == newItem.packageName &&
                oldItem.label == newItem.label &&
                oldItem.volumePercent == newItem.volumePercent &&
                oldItem.isMuted == newItem.isMuted &&
                oldItem.isActive == newItem.isActive

        override fun getChangePayload(oldItem: AppVolumeItem, newItem: AppVolumeItem): Any? =
            if (oldItem.label == newItem.label && oldItem.icon === newItem.icon) {
                PAYLOAD_STATE_ONLY
            } else {
                null
            }
    }

    companion object {
        private const val PAYLOAD_STATE_ONLY = "payload_state_only"
    }
}
