/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;
import android.util.Range;

import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;
import androidx.preference.SeekBarPreference;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;

import org.avium.loshalshim.hardware.DisplayMode;
import org.avium.loshalshim.hardware.HSIC;
import org.avium.loshalshim.hardware.LineageHardwareManager;
import org.avium.loshalshim.hardware.LiveDisplayConfig;
import org.avium.loshalshim.hardware.LiveDisplayManager;

import java.util.ArrayList;
import java.util.List;

public class LosLiveDisplayFragment extends SettingsPreferenceFragment {
    private LiveDisplayManager mLiveDisplay;
    private LineageHardwareManager mHardware;
    private LiveDisplayConfig mConfig;

    @Override
    public int getMetricsCategory() {
        return SettingsEnums.PAGE_UNKNOWN;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requireActivity().setTitle(R.string.los_livedisplay_title);
        final Context ctx = requireContext();
        mLiveDisplay = LiveDisplayManager.getInstance(ctx);
        mHardware = LineageHardwareManager.getInstance(ctx);
        mConfig = mLiveDisplay.getConfig();

        PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(ctx);
        setPreferenceScreen(screen);

        if (mConfig == null || !mConfig.isAvailable()) {
            finish();
            return;
        }
        buildPreferences(ctx, screen);
    }

    private void buildPreferences(Context ctx, PreferenceScreen screen) {
        // 1. LiveDisplay mode
        List<CharSequence> modeEntries = new ArrayList<>();
        List<CharSequence> modeValues = new ArrayList<>();
        modeEntries.add(getString(R.string.los_livedisplay_mode_off));
        modeValues.add(String.valueOf(LiveDisplayManager.MODE_OFF));
        if (mConfig.hasFeature(LiveDisplayManager.MODE_AUTO)) {
            modeEntries.add(getString(R.string.los_livedisplay_mode_auto));
            modeValues.add(String.valueOf(LiveDisplayManager.MODE_AUTO));
        }
        if (mConfig.hasFeature(LiveDisplayManager.MODE_DAY)) {
            modeEntries.add(getString(R.string.los_livedisplay_mode_day));
            modeValues.add(String.valueOf(LiveDisplayManager.MODE_DAY));
        }
        if (mConfig.hasFeature(LiveDisplayManager.MODE_NIGHT)) {
            modeEntries.add(getString(R.string.los_livedisplay_mode_night));
            modeValues.add(String.valueOf(LiveDisplayManager.MODE_NIGHT));
        }
        if (mConfig.hasFeature(LiveDisplayManager.MODE_OUTDOOR)) {
            modeEntries.add(getString(R.string.los_livedisplay_mode_outdoor));
            modeValues.add(String.valueOf(LiveDisplayManager.MODE_OUTDOOR));
        }
        if (modeValues.size() > 1) {
            ListPreference modePref = new ListPreference(ctx);
            modePref.setKey("los_ld_mode");
            modePref.setTitle(R.string.los_livedisplay_mode_title);
            modePref.setEntries(modeEntries.toArray(new CharSequence[0]));
            modePref.setEntryValues(modeValues.toArray(new CharSequence[0]));
            modePref.setValue(String.valueOf(mLiveDisplay.getMode()));
            modePref.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            modePref.setOnPreferenceChangeListener((p, val) -> {
                mLiveDisplay.setMode(Integer.parseInt(val.toString()));
                return true;
            });
            screen.addPreference(modePref);
        }

        // 2. Day & Night color temperatures (100K steps)
        if (mConfig.hasFeature(LiveDisplayManager.MODE_DAY)
                || mConfig.hasFeature(LiveDisplayManager.MODE_NIGHT)) {
            Range<Integer> range = mConfig.getColorTemperatureRange();
            int minK = range != null ? range.getLower() : 1000;
            int maxK = range != null ? range.getUpper() : 10000;

            SeekBarPreference dayPref = createTempSeekBar(ctx, "los_ld_day_temp",
                    R.string.los_livedisplay_day_temp_title, minK, maxK,
                    mLiveDisplay.getDayColorTemperature(),
                    k -> mLiveDisplay.setDayColorTemperature(k));
            screen.addPreference(dayPref);

            SeekBarPreference nightPref = createTempSeekBar(ctx, "los_ld_night_temp",
                    R.string.los_livedisplay_night_temp_title, minK, maxK,
                    mLiveDisplay.getNightColorTemperature(),
                    k -> mLiveDisplay.setNightColorTemperature(k));
            screen.addPreference(nightPref);
        }

        // 3. Display Modes (IDisplayModes)
        if (mConfig.hasFeature(LiveDisplayManager.FEATURE_DISPLAY_MODES)) {
            DisplayMode[] modes = mHardware.getDisplayModes();
            if (modes != null && modes.length > 0) {
                ListPreference profilePref = new ListPreference(ctx);
                profilePref.setKey("los_ld_profile");
                profilePref.setTitle(R.string.los_livedisplay_color_profile_title);
                CharSequence[] names = new CharSequence[modes.length];
                CharSequence[] ids = new CharSequence[modes.length];
                for (int i = 0; i < modes.length; i++) {
                    names[i] = modes[i].name;
                    ids[i] = String.valueOf(modes[i].id);
                }
                profilePref.setEntries(names);
                profilePref.setEntryValues(ids);
                DisplayMode cur = mHardware.getCurrentDisplayMode();
                if (cur != null) {
                    profilePref.setValue(String.valueOf(cur.id));
                }
                profilePref.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
                profilePref.setOnPreferenceChangeListener((p, val) -> {
                    int targetId = Integer.parseInt(val.toString());
                    for (DisplayMode dm : modes) {
                        if (dm.id == targetId) {
                            mHardware.setDisplayMode(dm, true);
                            break;
                        }
                    }
                    return true;
                });
                screen.addPreference(profilePref);
            }
        }

        // 4. Boolean feature toggles
        if (mConfig.hasFeature(LiveDisplayManager.MODE_OUTDOOR)) {
            screen.addPreference(createSwitch(ctx, "los_ld_outdoor",
                    R.string.los_livedisplay_auto_outdoor_title,
                    R.string.los_livedisplay_auto_outdoor_summary,
                    mLiveDisplay.isAutomaticOutdoorModeEnabled(),
                    v -> mLiveDisplay.setAutomaticOutdoorModeEnabled(v)));
        }
        if (mHardware.isSupported(LineageHardwareManager.FEATURE_READING_ENHANCEMENT)) {
            screen.addPreference(createSwitch(ctx, "los_ld_reading",
                    R.string.los_livedisplay_reading_mode_title,
                    R.string.los_livedisplay_reading_mode_summary,
                    mHardware.get(LineageHardwareManager.FEATURE_READING_ENHANCEMENT),
                    v -> mHardware.set(LineageHardwareManager.FEATURE_READING_ENHANCEMENT, v)));
        }
        if (mConfig.hasFeature(LiveDisplayManager.FEATURE_ANTI_FLICKER)) {
            screen.addPreference(createSwitch(ctx, "los_ld_antiflicker",
                    R.string.los_livedisplay_anti_flicker_title,
                    R.string.los_livedisplay_anti_flicker_summary,
                    mLiveDisplay.isAntiFlickerEnabled(),
                    v -> mLiveDisplay.setAntiFlickerEnabled(v)));
        }
        if (mConfig.hasFeature(LiveDisplayManager.FEATURE_CABC)) {
            screen.addPreference(createSwitch(ctx, "los_ld_cabc",
                    R.string.los_livedisplay_cabc_title,
                    R.string.los_livedisplay_cabc_summary,
                    mLiveDisplay.isCABCEnabled(),
                    v -> mLiveDisplay.setCABCEnabled(v)));
        }
        if (mConfig.hasFeature(LiveDisplayManager.FEATURE_COLOR_ENHANCEMENT)) {
            screen.addPreference(createSwitch(ctx, "los_ld_color_enhance",
                    R.string.los_livedisplay_color_enhance_title,
                    R.string.los_livedisplay_color_enhance_summary,
                    mLiveDisplay.isColorEnhancementEnabled(),
                    v -> mLiveDisplay.setColorEnhancementEnabled(v)));
        }
        if (mConfig.hasFeature(LiveDisplayManager.FEATURE_AUTO_CONTRAST)) {
            screen.addPreference(createSwitch(ctx, "los_ld_auto_contrast",
                    R.string.los_livedisplay_auto_contrast_title,
                    R.string.los_livedisplay_auto_contrast_summary,
                    mLiveDisplay.isAutoContrastEnabled(),
                    v -> mLiveDisplay.setAutoContrastEnabled(v)));
        }

        // 5. RGB Color Calibration
        if (mConfig.hasFeature(LiveDisplayManager.FEATURE_COLOR_ADJUSTMENT)) {
            PreferenceCategory rgbCat = new PreferenceCategory(ctx);
            rgbCat.setTitle(R.string.los_livedisplay_color_calib_category);
            screen.addPreference(rgbCat);

            final float[] adj = mLiveDisplay.getColorAdjustment();
            final float[] rgb = (adj != null && adj.length == 3) ? adj : new float[]{1f, 1f, 1f};
            final int[] titles = {
                R.string.los_livedisplay_color_red,
                R.string.los_livedisplay_color_green,
                R.string.los_livedisplay_color_blue,
            };
            final SeekBarPreference[] bars = new SeekBarPreference[3];
            for (int i = 0; i < 3; i++) {
                final int ch = i;
                SeekBarPreference sb = new SeekBarPreference(ctx);
                sb.setKey("los_ld_rgb_" + i);
                sb.setTitle(titles[i]);
                sb.setMin(10);
                sb.setMax(100);
                sb.setValue(Math.max(10, Math.min(100, Math.round(rgb[i] * 100f))));
                sb.setShowSeekBarValue(true);
                sb.setUpdatesContinuously(true);
                sb.setOnPreferenceChangeListener((p, val) -> {
                    rgb[ch] = ((Integer) val) / 100f;
                    mLiveDisplay.setColorAdjustment(rgb);
                    return true;
                });
                bars[i] = sb;
                rgbCat.addPreference(sb);
            }
            Preference resetRgb = new Preference(ctx);
            resetRgb.setTitle(R.string.los_livedisplay_reset_title);
            resetRgb.setOnPreferenceClickListener(p -> {
                rgb[0] = rgb[1] = rgb[2] = 1f;
                mLiveDisplay.setColorAdjustment(rgb);
                for (SeekBarPreference b : bars) b.setValue(100);
                return true;
            });
            rgbCat.addPreference(resetRgb);
        }

        // 6. HSIC Picture Adjustment
        if (mConfig.hasFeature(LiveDisplayManager.FEATURE_PICTURE_ADJUSTMENT)) {
            PreferenceCategory paCat = new PreferenceCategory(ctx);
            paCat.setTitle(R.string.los_livedisplay_picture_adj_category);
            screen.addPreference(paCat);

            final HSIC cur = mLiveDisplay.getPictureAdjustment();
            final HSIC def = mLiveDisplay.getDefaultPictureAdjustment();
            final float[] vals = cur != null ? cur.toFloatArray()
                    : (def != null ? def.toFloatArray() : new float[]{0f, 0f, 0f, 0f, 0f});
            final List<Range<Float>> ranges = mConfig.getPictureAdjustmentRanges();
            final int[] labels = {
                R.string.los_livedisplay_adj_hue,
                R.string.los_livedisplay_adj_saturation,
                R.string.los_livedisplay_adj_intensity,
                R.string.los_livedisplay_adj_contrast,
            };
            final SeekBarPreference[] paBars = new SeekBarPreference[4];
            for (int i = 0; i < 4; i++) {
                final int idx = i;
                Range<Float> r = (ranges != null && ranges.size() > i) ? ranges.get(i) : null;
                final float lo = r != null ? r.getLower() : -180f;
                final float hi = r != null ? r.getUpper() : 180f;
                SeekBarPreference sb = new SeekBarPreference(ctx);
                sb.setKey("los_ld_pa_" + i);
                sb.setTitle(labels[i]);
                sb.setMin(0);
                sb.setMax(100);
                int pct = hi > lo ? Math.round(((vals[i] - lo) / (hi - lo)) * 100f) : 50;
                sb.setValue(Math.max(0, Math.min(100, pct)));
                sb.setShowSeekBarValue(true);
                sb.setUpdatesContinuously(true);
                sb.setOnPreferenceChangeListener((p, v) -> {
                    vals[idx] = lo + (((Integer) v) / 100f) * (hi - lo);
                    mLiveDisplay.setPictureAdjustment(
                            new HSIC(vals[0], vals[1], vals[2], vals[3], vals[4]));
                    return true;
                });
                paBars[i] = sb;
                paCat.addPreference(sb);
            }
            Preference resetPa = new Preference(ctx);
            resetPa.setTitle(R.string.los_livedisplay_reset_title);
            resetPa.setOnPreferenceClickListener(p -> {
                if (def != null) {
                    float[] d = def.toFloatArray();
                    System.arraycopy(d, 0, vals, 0, Math.min(d.length, vals.length));
                    mLiveDisplay.setPictureAdjustment(def);
                    for (int i = 0; i < 4; i++) {
                        Range<Float> r = (ranges != null && ranges.size() > i) ? ranges.get(i) : null;
                        float lo = r != null ? r.getLower() : -180f;
                        float hi = r != null ? r.getUpper() : 180f;
                        int pct = hi > lo ? Math.round(((vals[i] - lo) / (hi - lo)) * 100f) : 50;
                        paBars[i].setValue(Math.max(0, Math.min(100, pct)));
                    }
                }
                return true;
            });
            paCat.addPreference(resetPa);
        }
    }

    private SeekBarPreference createTempSeekBar(Context ctx, String key, int titleRes,
            int minK, int maxK, int curK, java.util.function.IntConsumer setter) {
        SeekBarPreference sb = new SeekBarPreference(ctx);
        sb.setKey(key);
        sb.setTitle(titleRes);
        int minStep = Math.max(10, minK / 100);
        int maxStep = Math.max(minStep + 1, maxK / 100);
        int curStep = Math.max(minStep, Math.min(maxStep, curK / 100));
        sb.setMin(minStep);
        sb.setMax(maxStep);
        sb.setValue(curStep);
        sb.setShowSeekBarValue(false);
        sb.setSummary((curStep * 100) + "K");
        sb.setUpdatesContinuously(true);
        sb.setOnPreferenceChangeListener((p, val) -> {
            int k = ((Integer) val) * 100;
            p.setSummary(k + "K");
            setter.accept(k);
            return true;
        });
        return sb;
    }

    private SwitchPreferenceCompat createSwitch(Context ctx, String key, int titleRes,
            int summaryRes, boolean checked, java.util.function.Consumer<Boolean> setter) {
        SwitchPreferenceCompat sw = new SwitchPreferenceCompat(ctx);
        sw.setKey(key);
        sw.setTitle(titleRes);
        sw.setSummary(summaryRes);
        sw.setChecked(checked);
        sw.setOnPreferenceChangeListener((p, val) -> {
            setter.accept((Boolean) val);
            return true;
        });
        return sw;
    }
}
