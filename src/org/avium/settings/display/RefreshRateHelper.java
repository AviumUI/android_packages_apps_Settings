/*
 * Copyright (C) 2026 The AviumUI Project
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

package org.avium.settings.display;

import android.content.ContentResolver;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.provider.DeviceConfig;
import android.provider.Settings;
import android.view.Display;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.settings.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Hardware capability query and Settings.System read/write helper for display refresh rate.
 *
 * <p>Preserves exact {@link Display.Mode#getRefreshRate()} float values when writing
 * {@link Settings.System#MIN_REFRESH_RATE} and {@link Settings.System#PEAK_REFRESH_RATE} so
 * {@code DisplayModeDirector} matches modes cleanly within {@code FLOAT_TOLERANCE} (0.01f),
 * including fractional refresh rates such as 59.94 Hz or 119.88 Hz.
 */
public final class RefreshRateHelper {

    private static final float INVALID_REFRESH_RATE = -1f;

    private RefreshRateHelper() {}

    /** Represents a distinct refresh rate supported at the active display resolution. */
    public static final class RateOption {
        public final int roundedHz;
        public final float exactRate;

        public RateOption(int roundedHz, float exactRate) {
            this.roundedHz = roundedHz;
            this.exactRate = exactRate;
        }
    }

    /** Snapshot of the device's supported refresh rates and current effective settings. */
    public static final class RefreshRateState {
        @NonNull public final List<RateOption> supportedRates;
        @NonNull public final RateOption effectiveMin;
        @NonNull public final RateOption effectivePeak;
        public final boolean isFixedMode;

        public RefreshRateState(
                @NonNull List<RateOption> supportedRates,
                @NonNull RateOption effectiveMin,
                @NonNull RateOption effectivePeak,
                boolean isFixedMode) {
            this.supportedRates = supportedRates;
            this.effectiveMin = effectiveMin;
            this.effectivePeak = effectivePeak;
            this.isFixedMode = isFixedMode;
        }
    }

    /**
     * Queries {@link Display#DEFAULT_DISPLAY} for supported modes matching the active mode's
     * physical resolution, deduplicated by rounded Hz in ascending order while preserving exact
     * {@link Display.Mode#getRefreshRate()} floats.
     */
    @NonNull
    public static List<RateOption> getSupportedRates(@NonNull Context context) {
        final DisplayManager dm = context.getSystemService(DisplayManager.class);
        final Display display = dm != null ? dm.getDisplay(Display.DEFAULT_DISPLAY) : null;
        if (display == null) {
            return Collections.emptyList();
        }

        final Display.Mode[] modes = display.getSupportedModes();
        if (modes == null || modes.length == 0) {
            return Collections.emptyList();
        }

        final Display.Mode activeMode = display.getMode();
        TreeMap<Integer, Float> rateMap = collectRatesForResolution(modes, activeMode, true);
        if (rateMap.isEmpty()) {
            rateMap = collectRatesForResolution(modes, activeMode, false);
        }

        final List<RateOption> result = new ArrayList<>(rateMap.size());
        for (Map.Entry<Integer, Float> entry : rateMap.entrySet()) {
            result.add(new RateOption(entry.getKey(), entry.getValue()));
        }
        return Collections.unmodifiableList(result);
    }

    @NonNull
    private static TreeMap<Integer, Float> collectRatesForResolution(
            @NonNull Display.Mode[] modes,
            @Nullable Display.Mode activeMode,
            boolean matchActiveResolution) {
        final TreeMap<Integer, Float> ratesByHz = new TreeMap<>();
        final int activeModeId = activeMode != null ? activeMode.getModeId() : -1;
        final int activeWidth = activeMode != null ? activeMode.getPhysicalWidth() : -1;
        final int activeHeight = activeMode != null ? activeMode.getPhysicalHeight() : -1;
        int activeHz = -1;

        for (Display.Mode mode : modes) {
            if (matchActiveResolution && activeMode != null) {
                if (mode.getPhysicalWidth() != activeWidth
                        || mode.getPhysicalHeight() != activeHeight) {
                    continue;
                }
            }
            final float exactRate = mode.getRefreshRate();
            final int hz = Math.round(exactRate);
            if (hz <= 0 || Float.isNaN(exactRate) || Float.isInfinite(exactRate)) {
                continue;
            }

            final boolean isActiveMode = activeMode != null && mode.getModeId() == activeModeId;
            if (isActiveMode) {
                ratesByHz.put(hz, exactRate);
                activeHz = hz;
                continue;
            }

            final Float existing = ratesByHz.get(hz);
            if (existing == null) {
                ratesByHz.put(hz, exactRate);
            } else if (hz != activeHz
                    && Math.abs(exactRate - hz) < Math.abs(existing - hz)) {
                ratesByHz.put(hz, exactRate);
            }
        }
        return ratesByHz;
    }

    /** Returns true if the default display supports at least two distinct refresh rates. */
    public static boolean isSupported(@NonNull Context context) {
        return getSupportedRates(context).size() >= 2;
    }

    /** Computes the current effective refresh rate state from {@link Settings.System}. */
    @Nullable
    public static RefreshRateState getState(@NonNull Context context) {
        final List<RateOption> rates = getSupportedRates(context);
        if (rates.isEmpty()) {
            return null;
        }

        final RateOption lowest = rates.get(0);
        final RateOption highest = rates.get(rates.size() - 1);
        final ContentResolver cr = context.getContentResolver();

        final float rawMin = Settings.System.getFloat(cr, Settings.System.MIN_REFRESH_RATE, 0f);
        final float rawPeak = Settings.System.getFloat(
                cr, Settings.System.PEAK_REFRESH_RATE, INVALID_REFRESH_RATE);

        final float resolvedMin;
        if (Float.isInfinite(rawMin)) {
            resolvedMin = highest.exactRate;
        } else if (rawMin <= 0f || Float.isNaN(rawMin)) {
            resolvedMin = lowest.exactRate;
        } else {
            resolvedMin = rawMin;
        }

        float resolvedPeak;
        if (Float.isInfinite(rawPeak)) {
            resolvedPeak = highest.exactRate;
        } else if (rawPeak < 0f || Float.isNaN(rawPeak)) {
            resolvedPeak = getDefaultPeakRefreshRate(context, highest.exactRate);
        } else if (rawPeak == 0f) {
            resolvedPeak = highest.exactRate;
        } else {
            resolvedPeak = rawPeak;
        }

        // Mirror DisplayModeDirector's Math.max(minRefreshRate, peakRefreshRate) clamping.
        if (resolvedMin > resolvedPeak) {
            resolvedPeak = resolvedMin;
        }

        final RateOption effectiveMin = findClosest(rates, resolvedMin);
        RateOption effectivePeak = findClosest(rates, resolvedPeak);
        if (effectiveMin.roundedHz > effectivePeak.roundedHz) {
            effectivePeak = effectiveMin;
        }

        final boolean isFixed = effectiveMin.roundedHz >= effectivePeak.roundedHz
                || resolvedMin >= resolvedPeak - 0.5f;
        return new RefreshRateState(rates, effectiveMin, effectivePeak, isFixed);
    }

    private static float getDefaultPeakRefreshRate(
            @NonNull Context context, float fallbackHighestRate) {
        float defaultPeak = INVALID_REFRESH_RATE;
        try {
            defaultPeak = DeviceConfig.getFloat(
                    DeviceConfig.NAMESPACE_DISPLAY_MANAGER,
                    DisplayManager.DeviceConfig.KEY_PEAK_REFRESH_RATE_DEFAULT,
                    INVALID_REFRESH_RATE);
        } catch (RuntimeException ignored) {
            // Fall through to framework config resource.
        }
        if (defaultPeak <= 0f) {
            defaultPeak = (float) context.getResources().getInteger(
                    com.android.internal.R.integer.config_defaultPeakRefreshRate);
        }
        return defaultPeak > 0f ? defaultPeak : fallbackHighestRate;
    }

    @NonNull
    public static RateOption findClosest(@NonNull List<RateOption> rates, float targetRate) {
        RateOption best = rates.get(0);
        float bestDiff = Math.abs(best.exactRate - targetRate);
        for (int i = 1; i < rates.size(); i++) {
            final RateOption candidate = rates.get(i);
            final float diff = Math.abs(candidate.exactRate - targetRate);
            if (diff < bestDiff) {
                best = candidate;
                bestDiff = diff;
            }
        }
        return best;
    }

    @Nullable
    public static RateOption findByRoundedHz(@NonNull List<RateOption> rates, int roundedHz) {
        for (RateOption option : rates) {
            if (option.roundedHz == roundedHz) {
                return option;
            }
        }
        return null;
    }

    /** Switches to Dynamic mode, keeping current peak if above minimum, else using highest rate. */
    public static void setDynamicMode(@NonNull Context context) {
        final RefreshRateState state = getState(context);
        if (state == null || state.supportedRates.size() < 2) {
            return;
        }
        final RateOption lowest = state.supportedRates.get(0);
        final RateOption highest = state.supportedRates.get(state.supportedRates.size() - 1);
        final RateOption targetPeak =
                state.effectivePeak.roundedHz > lowest.roundedHz ? state.effectivePeak : highest;
        writeRefreshRates(context, lowest.exactRate, targetPeak.exactRate);
    }

    /** Switches to Fixed mode, locking both min and peak to the current effective peak rate. */
    public static void setFixedMode(@NonNull Context context) {
        final RefreshRateState state = getState(context);
        if (state == null || state.supportedRates.isEmpty()) {
            return;
        }
        final RateOption target = state.effectivePeak;
        writeRefreshRates(context, target.exactRate, target.exactRate);
    }

    /** Locks both min and peak refresh rate to {@code target}. */
    public static void setFixedRate(@NonNull Context context, @NonNull RateOption target) {
        writeRefreshRates(context, target.exactRate, target.exactRate);
    }

    /** Updates minimum refresh rate in Dynamic mode, raising peak if {@code newMin > peak}. */
    public static void setDynamicMinRate(@NonNull Context context, @NonNull RateOption newMin) {
        final RefreshRateState state = getState(context);
        if (state == null) {
            return;
        }
        final RateOption targetPeak =
                newMin.roundedHz > state.effectivePeak.roundedHz ? newMin : state.effectivePeak;
        writeRefreshRates(context, newMin.exactRate, targetPeak.exactRate);
    }

    /** Updates maximum refresh rate in Dynamic mode, lowering min if {@code newPeak < min}. */
    public static void setDynamicPeakRate(@NonNull Context context, @NonNull RateOption newPeak) {
        final RefreshRateState state = getState(context);
        if (state == null) {
            return;
        }
        final RateOption targetMin =
                newPeak.roundedHz < state.effectiveMin.roundedHz ? newPeak : state.effectiveMin;
        writeRefreshRates(context, targetMin.exactRate, newPeak.exactRate);
    }

    /** Writes both {@code min_refresh_rate} and {@code peak_refresh_rate} in safe order. */
    public static void writeRefreshRates(
            @NonNull Context context, float minRate, float peakRate) {
        final float clampedPeak = Math.max(minRate, peakRate);
        final ContentResolver cr = context.getContentResolver();
        final float currentPeak = Settings.System.getFloat(cr, Settings.System.PEAK_REFRESH_RATE, 0f);
        if (Float.isInfinite(currentPeak) || currentPeak <= 0f || clampedPeak >= currentPeak) {
            Settings.System.putFloat(cr, Settings.System.PEAK_REFRESH_RATE, clampedPeak);
            Settings.System.putFloat(cr, Settings.System.MIN_REFRESH_RATE, minRate);
        } else {
            Settings.System.putFloat(cr, Settings.System.MIN_REFRESH_RATE, minRate);
            Settings.System.putFloat(cr, Settings.System.PEAK_REFRESH_RATE, clampedPeak);
        }
    }

    @NonNull
    public static String formatHz(@NonNull Context context, int hz) {
        return context.getString(R.string.avium_refresh_rate_hz_format, hz);
    }

    @NonNull
    public static String formatEntrySummary(
            @NonNull Context context, @NonNull RefreshRateState state) {
        if (state.isFixedMode) {
            return context.getString(
                    R.string.avium_refresh_rate_summary_fixed, state.effectivePeak.roundedHz);
        }
        return context.getString(
                R.string.avium_refresh_rate_summary_dynamic,
                state.effectiveMin.roundedHz,
                state.effectivePeak.roundedHz);
    }
}
