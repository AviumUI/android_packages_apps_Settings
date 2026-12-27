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

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.android.settings.R
import com.android.settings.Utils
import com.google.android.material.materialswitch.MaterialSwitch

/**
 * Shared controller for the Material 3 Expressive per-app volume bottom sheet.
 * Hosted by [AppVolumePanelService] (overlay dialog that does not pause foreground video apps)
 * and [AppVolumePanelActivity] (fallback when launched as an Activity intent).
 */
class AppVolumeSheetController(
    private val context: Context,
    private val rootView: View,
    private val window: Window,
    private val onDismissComplete: () -> Unit,
    private val onOpenSoundSettings: () -> Unit,
) : AppVolumeAdapter.Listener {

    private val audioManager: AudioManager =
        checkNotNull(context.getSystemService(AudioManager::class.java))

    private lateinit var scrimView: View
    private lateinit var sheetView: LinearLayout
    private lateinit var subtitleView: TextView
    private lateinit var resetButton: View
    private lateinit var recyclerView: AppVolumeRecyclerView
    private lateinit var emptyStateView: View
    private lateinit var multiAudioCard: View
    private lateinit var multiAudioSwitch: MaterialSwitch
    private lateinit var footerView: View

    private lateinit var adapter: AppVolumeAdapter
    private val stateMerger = AppVolumeStateMerger()
    private val labelCache = HashMap<String, CharSequence>()
    private val iconCache = HashMap<String, Drawable>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentItems: List<AppVolumeItem> = emptyList()
    private var draggingPackage: String? = null
    private var isStarted = false
    private var isDismissing = false
    private var baseFooterBottomPadding = 0

    private val refreshRunnable = Runnable { refreshAppVolumes() }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            scheduleRefresh()
        }
    }

    private val multiAudioObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            updateMultiAudioSwitchUi()
        }
    }

    fun attach() {
        bindViews()
        setupEdgeToEdge()
        updateSheetConstraints()
        setupRecyclerView()
        setupActions()
        updateMultiAudioSwitchUi()
        refreshAppVolumes()
        animateIn()
    }

    fun start() {
        if (isStarted) return
        isStarted = true
        audioManager.registerAudioPlaybackCallback(playbackCallback, mainHandler)
        context.contentResolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.MULTI_AUDIO_FOCUS_ENABLED),
            false,
            multiAudioObserver,
            UserHandle.USER_CURRENT,
        )
        updateMultiAudioSwitchUi()
        refreshAppVolumes()
    }

    fun stop() {
        draggingPackage = null
        if (!isStarted) return
        isStarted = false
        mainHandler.removeCallbacks(refreshRunnable)
        audioManager.unregisterAudioPlaybackCallback(playbackCallback)
        context.contentResolver.unregisterContentObserver(multiAudioObserver)
    }

    fun resetSession() {
        draggingPackage = null
        currentItems = emptyList()
        stateMerger.resetSession()
    }

    fun refresh() {
        isDismissing = false
        sheetView.animate().cancel()
        sheetView.translationY = 0f
        sheetView.alpha = 1f
        updateMultiAudioSwitchUi()
        refreshAppVolumes()
    }

    fun onConfigurationChanged() {
        updateSheetConstraints()
        updateSystemBarAppearance()
    }

    fun dismiss() {
        if (isDismissing) return
        isDismissing = true
        if (!sheetView.isAttachedToWindow) {
            onDismissComplete()
            return
        }
        val endOffset = sheetView.height.takeIf { it > 0 }?.toFloat()
            ?: (SHEET_DEFAULT_SLIDE_DP * context.resources.displayMetrics.density)
        sheetView.animate().cancel()
        sheetView.animate()
            .translationY(endOffset)
            .alpha(0f)
            .setDuration(ANIM_EXIT_DURATION_MS)
            .setInterpolator(EXIT_INTERPOLATOR)
            .withEndAction {
                onDismissComplete()
            }
            .start()
    }

    private fun bindViews() {
        scrimView = rootView.findViewById(R.id.app_volume_scrim)
        sheetView = rootView.findViewById(R.id.app_volume_sheet)
        subtitleView = rootView.findViewById(R.id.app_volume_subtitle)
        resetButton = rootView.findViewById(R.id.app_volume_reset_button)
        recyclerView = rootView.findViewById(R.id.app_volume_list)
        emptyStateView = rootView.findViewById(R.id.app_volume_empty_state)
        multiAudioCard = rootView.findViewById(R.id.multi_audio_toggle_card)
        multiAudioSwitch = rootView.findViewById(R.id.multi_audio_switch)
        footerView = rootView.findViewById(R.id.app_volume_footer)
        baseFooterBottomPadding = footerView.paddingBottom
    }

    private fun setupEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        updateSystemBarAppearance()

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val navInsets = insets.getInsets(
                WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(navInsets.left, 0, navInsets.right, 0)
            footerView.setPadding(
                footerView.paddingLeft,
                footerView.paddingTop,
                footerView.paddingRight,
                baseFooterBottomPadding + navInsets.bottom,
            )
            insets
        }
        ViewCompat.requestApplyInsets(rootView)
    }

    private fun updateSystemBarAppearance() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightNavigationBars = !Utils.isNightMode(context)
    }

    private fun updateSheetConstraints() {
        val metrics = context.resources.displayMetrics
        val isPortrait =
            context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
        val maxWidth = context.resources.getDimensionPixelSize(R.dimen.app_volume_panel_max_width)
        val landscapeMargin = if (isPortrait) {
            0
        } else {
            context.resources.getDimensionPixelSize(R.dimen.app_volume_panel_landscape_margin)
        }
        val availableWidth = (metrics.widthPixels - landscapeMargin * 2).coerceAtLeast(0)
        val lp = sheetView.layoutParams
        val targetWidth = if (!isPortrait || metrics.widthPixels > maxWidth) {
            minOf(availableWidth, maxWidth)
        } else {
            ViewGroup.LayoutParams.MATCH_PARENT
        }
        if (lp.width != targetWidth) {
            lp.width = targetWidth
            sheetView.layoutParams = lp
        }
        recyclerView.maxHeightPx = (metrics.heightPixels * MAX_LIST_HEIGHT_RATIO).toInt()
    }

    private fun animateIn() {
        sheetView.alpha = 0f
        sheetView.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (sheetView.viewTreeObserver.isAlive) {
                        sheetView.viewTreeObserver.removeOnPreDrawListener(this)
                    }
                    val startOffset = sheetView.height.takeIf { it > 0 }?.toFloat()
                        ?: (SHEET_DEFAULT_SLIDE_DP * context.resources.displayMetrics.density)
                    sheetView.translationY = startOffset
                    sheetView.animate()
                        .translationY(0f)
                        .alpha(1f)
                        .setDuration(ANIM_ENTER_DURATION_MS)
                        .setInterpolator(ENTER_INTERPOLATOR)
                        .start()
                    return true
                }
            }
        )
    }

    private fun setupRecyclerView() {
        adapter = AppVolumeAdapter(this)
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = adapter
        recyclerView.itemAnimator = null

        val spacingPx = context.resources.getDimensionPixelSize(R.dimen.app_volume_item_spacing)
        recyclerView.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(
                outRect: Rect,
                view: View,
                parent: RecyclerView,
                state: RecyclerView.State,
            ) {
                val position = parent.getChildAdapterPosition(view)
                if (position > 0) {
                    outRect.top = spacingPx
                }
            }
        })
    }

    private fun setupActions() {
        scrimView.setOnClickListener {
            dismiss()
        }

        resetButton.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            resetAllVolumes()
        }

        multiAudioCard.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            val newValue = !isMultiAudioFocusEnabled()
            setMultiAudioFocusEnabled(newValue)
            multiAudioSwitch.isChecked = newValue
            updateMultiAudioAccessibility(newValue)
        }

        rootView.findViewById<View>(R.id.app_volume_settings_button).setOnClickListener {
            onOpenSoundSettings()
        }

        rootView.findViewById<View>(R.id.app_volume_done_button).setOnClickListener {
            dismiss()
        }
    }

    private fun scheduleRefresh() {
        mainHandler.removeCallbacks(refreshRunnable)
        mainHandler.postDelayed(refreshRunnable, REFRESH_DEBOUNCE_MS)
    }

    private fun refreshAppVolumes() {
        val rawSnapshots = try {
            audioManager.listAppVolumes().map { AppVolumeSnapshot.from(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list app volumes", e)
            emptyList()
        }

        val merged = stateMerger.merge(
            rawSnapshots = rawSnapshots,
            draggingPackage = draggingPackage,
            currentItems = currentItems,
            labelResolver = ::resolveAppLabel,
            iconResolver = ::resolveAppIcon,
        )
        applyItems(merged)
    }

    private fun applyItems(items: List<AppVolumeItem>) {
        currentItems = items
        adapter.submitList(items)

        val isEmpty = items.isEmpty()
        recyclerView.visibility = if (isEmpty) View.GONE else View.VISIBLE
        emptyStateView.visibility = if (isEmpty) View.VISIBLE else View.GONE

        val activeCount = items.count { it.isActive }
        if (activeCount > 0) {
            subtitleView.text = context.resources.getQuantityString(
                R.plurals.app_volume_active_count,
                activeCount,
                activeCount,
            )
            subtitleView.visibility = View.VISIBLE
        } else {
            subtitleView.visibility = View.GONE
        }

        val hasAnyCustom = items.any { it.hasCustomSetting }
        resetButton.visibility = if (hasAnyCustom) View.VISIBLE else View.GONE
    }

    private fun resetAllVolumes() {
        if (currentItems.isEmpty()) return
        val updated = currentItems.map { item ->
            audioManager.setAppMute(item.packageName, false)
            audioManager.setAppVolume(item.packageName, 1.0f)
            stateMerger.recordUserVolumeChange(
                packageName = item.packageName,
                volumePercent = AppVolumeItem.MAX_VOLUME_PERCENT,
                isMuted = false,
            )
            item.copy(
                volumePercent = AppVolumeItem.MAX_VOLUME_PERCENT,
                isMuted = false,
            )
        }
        applyItems(updated)
    }

    override fun onVolumeChanged(
        packageName: String,
        volumePercent: Int,
        unmutedFromDrag: Boolean,
    ) {
        if (unmutedFromDrag) {
            audioManager.setAppMute(packageName, false)
        }
        audioManager.setAppVolume(packageName, AppVolumeItem.percentToVolume(volumePercent))

        val updated = currentItems.map { item ->
            if (item.packageName == packageName) {
                val muted = if (unmutedFromDrag) false else item.isMuted
                stateMerger.recordUserVolumeChange(packageName, volumePercent, muted)
                item.copy(volumePercent = volumePercent, isMuted = muted)
            } else {
                item
            }
        }
        currentItems = updated
        resetButton.visibility = if (updated.any { it.hasCustomSetting }) View.VISIBLE else View.GONE
    }

    override fun onMuteToggled(item: AppVolumeItem) {
        val targetMuted: Boolean
        val targetPercent: Int
        when {
            item.isMuted -> {
                targetMuted = false
                targetPercent = if (item.volumePercent == 0) {
                    AppVolumeItem.DEFAULT_UNMUTE_PERCENT
                } else {
                    item.volumePercent
                }
            }
            item.volumePercent == 0 -> {
                targetMuted = false
                targetPercent = AppVolumeItem.DEFAULT_UNMUTE_PERCENT
            }
            else -> {
                targetMuted = true
                targetPercent = item.volumePercent
            }
        }

        audioManager.setAppMute(item.packageName, targetMuted)
        if (targetPercent != item.volumePercent) {
            audioManager.setAppVolume(
                item.packageName,
                AppVolumeItem.percentToVolume(targetPercent),
            )
        }
        stateMerger.recordUserVolumeChange(item.packageName, targetPercent, targetMuted)

        val updated = currentItems.map { existing ->
            if (existing.packageName == item.packageName) {
                existing.copy(volumePercent = targetPercent, isMuted = targetMuted)
            } else {
                existing
            }
        }
        applyItems(updated)
    }

    override fun onDragStateChanged(packageName: String, isDragging: Boolean) {
        draggingPackage = if (isDragging) packageName else null
        if (!isDragging) {
            adapter.submitList(currentItems)
        }
    }

    private fun isMultiAudioFocusEnabled(): Boolean =
        Settings.System.getIntForUser(
            context.contentResolver,
            Settings.System.MULTI_AUDIO_FOCUS_ENABLED,
            0,
            UserHandle.USER_CURRENT,
        ) != 0

    private fun setMultiAudioFocusEnabled(enabled: Boolean) {
        Settings.System.putIntForUser(
            context.contentResolver,
            Settings.System.MULTI_AUDIO_FOCUS_ENABLED,
            if (enabled) 1 else 0,
            UserHandle.USER_CURRENT,
        )
    }

    private fun updateMultiAudioSwitchUi() {
        val enabled = isMultiAudioFocusEnabled()
        if (multiAudioSwitch.isChecked != enabled) {
            multiAudioSwitch.isChecked = enabled
        }
        updateMultiAudioAccessibility(enabled)
    }

    private fun updateMultiAudioAccessibility(enabled: Boolean) {
        multiAudioCard.stateDescription = context.getString(
            if (enabled) R.string.switch_on_text else R.string.switch_off_text
        )
    }

    private fun resolveAppLabel(packageName: String): CharSequence =
        labelCache.getOrPut(packageName) {
            val label = Utils.getApplicationLabel(context, packageName)
            if (label.isNullOrBlank()) packageName else label
        }

    private fun resolveAppIcon(packageName: String): Drawable =
        iconCache.getOrPut(packageName) {
            try {
                val ai = context.packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.MATCH_ANY_USER,
                )
                context.packageManager.getApplicationIcon(ai)
            } catch (e: PackageManager.NameNotFoundException) {
                Log.w(TAG, "Failed to load icon for $packageName", e)
                context.packageManager.defaultActivityIcon
            }
        }

    companion object {
        private const val TAG = "AppVolumeSheetCtrl"
        private const val REFRESH_DEBOUNCE_MS = 120L
        private const val MAX_LIST_HEIGHT_RATIO = 0.42f
        private const val ANIM_ENTER_DURATION_MS = 350L
        private const val ANIM_EXIT_DURATION_MS = 200L
        private val ENTER_INTERPOLATOR = PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f)
        private val EXIT_INTERPOLATOR = PathInterpolator(0.3f, 0.0f, 0.8f, 0.15f)
        private const val SHEET_DEFAULT_SLIDE_DP = 320f
    }
}
