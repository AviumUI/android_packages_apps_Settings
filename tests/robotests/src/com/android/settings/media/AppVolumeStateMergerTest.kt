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

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppVolumeStateMergerTest {

    @Test
    fun merge_deduplicatesTracksPreferringActive() {
        val merger = AppVolumeStateMerger()
        val items = merger.merge(
            rawSnapshots = listOf(
                AppVolumeSnapshot("com.music.app", volumePercent = 100, isMuted = false, isActive = false),
                AppVolumeSnapshot("com.music.app", volumePercent = 60, isMuted = false, isActive = true),
            ),
            draggingPackage = null,
            currentItems = emptyList(),
            labelResolver = { "Music" },
            iconResolver = { null },
        )

        assertThat(items).hasSize(1)
        assertThat(items[0].packageName).isEqualTo("com.music.app")
        assertThat(items[0].volumePercent).isEqualTo(60)
        assertThat(items[0].isActive).isTrue()
    }

    @Test
    fun merge_keepsSessionAppVisibleWhenPausedAndFiltersUntouchedInactive() {
        val merger = AppVolumeStateMerger()
        val initial = merger.merge(
            rawSnapshots = listOf(
                AppVolumeSnapshot("com.music.app", volumePercent = 80, isMuted = false, isActive = true),
                AppVolumeSnapshot("com.idle.system", volumePercent = 100, isMuted = false, isActive = false),
                AppVolumeSnapshot("com.muted.game", volumePercent = 100, isMuted = true, isActive = false),
            ),
            draggingPackage = null,
            currentItems = emptyList(),
            labelResolver = { it },
            iconResolver = { null },
        )

        assertThat(initial.map { it.packageName })
            .containsExactly("com.music.app", "com.muted.game")
            .inOrder()

        val afterPause = merger.merge(
            rawSnapshots = listOf(
                AppVolumeSnapshot("com.muted.game", volumePercent = 100, isMuted = true, isActive = false),
            ),
            draggingPackage = null,
            currentItems = initial,
            labelResolver = { it },
            iconResolver = { null },
        )

        assertThat(afterPause.map { it.packageName })
            .containsExactly("com.music.app", "com.muted.game")
            .inOrder()
        assertThat(afterPause[0].isActive).isFalse()
        assertThat(afterPause[0].volumePercent).isEqualTo(80)
    }

    @Test
    fun merge_preservesDraggingSliderValueAgainstStaleCallback() {
        val merger = AppVolumeStateMerger()
        val initial = merger.merge(
            rawSnapshots = listOf(
                AppVolumeSnapshot("com.video.app", volumePercent = 50, isMuted = false, isActive = true),
            ),
            draggingPackage = null,
            currentItems = emptyList(),
            labelResolver = { "Video" },
            iconResolver = { null },
        )

        val dragging = listOf(initial[0].copy(volumePercent = 25, isMuted = false))
        val refreshed = merger.merge(
            rawSnapshots = listOf(
                AppVolumeSnapshot("com.video.app", volumePercent = 50, isMuted = true, isActive = true),
            ),
            draggingPackage = "com.video.app",
            currentItems = dragging,
            labelResolver = { "Video" },
            iconResolver = { null },
        )

        assertThat(refreshed[0].volumePercent).isEqualTo(25)
        assertThat(refreshed[0].isMuted).isFalse()
    }

    @Test
    fun volumeConversions_clampToValidRange() {
        assertThat(AppVolumeItem.volumeToPercent(-0.2f)).isEqualTo(0)
        assertThat(AppVolumeItem.volumeToPercent(0.654f)).isEqualTo(65)
        assertThat(AppVolumeItem.volumeToPercent(1.5f)).isEqualTo(100)
        assertThat(AppVolumeItem.percentToVolume(-10)).isEqualTo(0f)
        assertThat(AppVolumeItem.percentToVolume(50)).isEqualTo(0.5f)
        assertThat(AppVolumeItem.percentToVolume(120)).isEqualTo(1f)
    }
}
