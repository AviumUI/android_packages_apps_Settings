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

import android.graphics.drawable.Drawable
import android.media.AppVolume
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * UI model for a single app row in the per-app volume bottom sheet.
 */
data class AppVolumeItem(
    val packageName: String,
    val label: CharSequence,
    val icon: Drawable?,
    val volumePercent: Int,
    val isMuted: Boolean,
    val isActive: Boolean,
) {
    val isEffectivelyMuted: Boolean
        get() = isMuted || volumePercent == 0

    val hasCustomSetting: Boolean
        get() = isMuted || volumePercent < MAX_VOLUME_PERCENT

    companion object {
        const val MIN_VOLUME_PERCENT = 0
        const val MAX_VOLUME_PERCENT = 100
        const val DEFAULT_UNMUTE_PERCENT = 50

        fun volumeToPercent(volume: Float): Int =
            (volume.coerceIn(0f, 1f) * MAX_VOLUME_PERCENT).roundToInt()
                .coerceIn(MIN_VOLUME_PERCENT, MAX_VOLUME_PERCENT)

        fun percentToVolume(percent: Int): Float =
            percent.coerceIn(MIN_VOLUME_PERCENT, MAX_VOLUME_PERCENT) / MAX_VOLUME_PERCENT.toFloat()

        fun formatPercent(percent: Int, locale: Locale = Locale.getDefault()): String {
            val clamped = percent.coerceIn(MIN_VOLUME_PERCENT, MAX_VOLUME_PERCENT)
            return NumberFormat.getPercentInstance(locale).format(clamped / 100.0)
        }
    }
}

/**
 * Framework-independent snapshot of an app's audio volume state.
 */
data class AppVolumeSnapshot(
    val packageName: String,
    val volumePercent: Int,
    val isMuted: Boolean,
    val isActive: Boolean,
) {
    companion object {
        fun from(appVolume: AppVolume): AppVolumeSnapshot = AppVolumeSnapshot(
            packageName = appVolume.packageName,
            volumePercent = AppVolumeItem.volumeToPercent(appVolume.volume),
            isMuted = appVolume.isMuted,
            isActive = appVolume.isActive,
        )
    }
}

/**
 * Deduplicates AudioFlinger track entries per package, preserves session stability when apps
 * briefly pause while the sheet is open, and guards the currently dragged slider from jumping.
 */
class AppVolumeStateMerger {
    private val sessionPackages = LinkedHashSet<String>()
    private val lastKnownSnapshots = LinkedHashMap<String, AppVolumeSnapshot>()
    private val displayOrder = LinkedHashMap<String, Int>()
    private var nextOrderIndex = 0

    fun resetSession() {
        sessionPackages.clear()
        lastKnownSnapshots.clear()
        displayOrder.clear()
        nextOrderIndex = 0
    }

    fun recordUserVolumeChange(packageName: String, volumePercent: Int, isMuted: Boolean) {
        val prev = lastKnownSnapshots[packageName]
        lastKnownSnapshots[packageName] = AppVolumeSnapshot(
            packageName = packageName,
            volumePercent = volumePercent.coerceIn(
                AppVolumeItem.MIN_VOLUME_PERCENT,
                AppVolumeItem.MAX_VOLUME_PERCENT,
            ),
            isMuted = isMuted,
            isActive = prev?.isActive ?: true,
        )
    }

    fun merge(
        rawSnapshots: List<AppVolumeSnapshot>,
        draggingPackage: String?,
        currentItems: List<AppVolumeItem>,
        labelResolver: (String) -> CharSequence,
        iconResolver: (String) -> Drawable?,
    ): List<AppVolumeItem> {
        val currentByPackage = currentItems.associateBy { it.packageName }

        // 1. Deduplicate by packageName (AudioFlinger may emit both active and inactive tracks).
        val deduped = LinkedHashMap<String, AppVolumeSnapshot>()
        for (snapshot in rawSnapshots) {
            val pkg = snapshot.packageName
            if (pkg.isBlank()) continue
            val existing = deduped[pkg]
            if (existing == null) {
                deduped[pkg] = snapshot
            } else if (!existing.isActive && snapshot.isActive) {
                deduped[pkg] = snapshot
            } else if (existing.isActive == snapshot.isActive) {
                deduped[pkg] = existing.copy(
                    isMuted = existing.isMuted || snapshot.isMuted,
                    volumePercent = minOf(existing.volumePercent, snapshot.volumePercent),
                )
            }
        }

        // 2. Track packages seen active in this session and keep their latest snapshot.
        for ((pkg, snapshot) in deduped) {
            if (snapshot.isActive) {
                sessionPackages.add(pkg)
            }
            lastKnownSnapshots[pkg] = snapshot
        }

        // 3. Select packages to display:
        //    - Any currently active package
        //    - Any package seen active earlier in this sheet session (prevents sliders disappearing on pause)
        //    - Any inactive track that currently has a custom volume (<100%) or is muted
        val selected = LinkedHashMap<String, AppVolumeSnapshot>()
        for ((pkg, snapshot) in deduped) {
            val isCustomized = snapshot.isMuted ||
                snapshot.volumePercent < AppVolumeItem.MAX_VOLUME_PERCENT
            if (snapshot.isActive || pkg in sessionPackages || isCustomized) {
                selected[pkg] = snapshot
            }
        }
        for (pkg in sessionPackages) {
            if (pkg !in selected) {
                val cached = lastKnownSnapshots[pkg]
                if (cached != null) {
                    selected[pkg] = cached.copy(isActive = false)
                }
            }
        }

        // 4. Preserve in-flight drag state so background AudioPlaybackCallbacks never yank the thumb.
        val resolvedItems = selected.values.map { snapshot ->
            val pkg = snapshot.packageName
            val draggingCurrent = if (pkg == draggingPackage) currentByPackage[pkg] else null
            val volumePercent = draggingCurrent?.volumePercent ?: snapshot.volumePercent
            val isMuted = draggingCurrent?.isMuted ?: snapshot.isMuted
            AppVolumeItem(
                packageName = pkg,
                label = currentByPackage[pkg]?.label ?: labelResolver(pkg),
                icon = currentByPackage[pkg]?.icon ?: iconResolver(pkg),
                volumePercent = volumePercent,
                isMuted = isMuted,
                isActive = snapshot.isActive,
            )
        }

        // 5. Stable ordering: new items are sorted (active first, then label), existing items keep order.
        val newItems = resolvedItems
            .filter { it.packageName !in displayOrder }
            .sortedWith(
                compareByDescending<AppVolumeItem> { it.isActive }
                    .thenBy { it.label.toString().lowercase(Locale.getDefault()) }
                    .thenBy { it.packageName }
            )
        for (item in newItems) {
            displayOrder[item.packageName] = nextOrderIndex++
        }

        return resolvedItems.sortedBy { displayOrder[it.packageName] ?: Int.MAX_VALUE }
    }
}
