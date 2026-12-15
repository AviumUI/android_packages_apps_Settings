/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;

import androidx.preference.ListPreference;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;

import org.avium.loshalshim.hardware.LineageHardwareManager;
import org.avium.loshalshim.hardware.TouchscreenGesture;
import org.avium.loshalshim.providers.LineageSettings;

public class LosTouchscreenGesturesFragment extends SettingsPreferenceFragment {
    @Override
    public int getMetricsCategory() {
        return SettingsEnums.PAGE_UNKNOWN;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requireActivity().setTitle(R.string.los_touch_gestures_title);
        final Context ctx = requireContext();
        final LineageHardwareManager hw = LineageHardwareManager.getInstance(ctx);
        if (!hw.isSupported(LineageHardwareManager.FEATURE_TOUCHSCREEN_GESTURES)) {
            finish();
            return;
        }
        final TouchscreenGesture[] gestures = hw.getTouchscreenGestures();
        if (gestures == null || gestures.length == 0) {
            finish();
            return;
        }

        PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(ctx);
        setPreferenceScreen(screen);

        SwitchPreferenceCompat haptic = new SwitchPreferenceCompat(ctx);
        haptic.setKey("los_tg_haptic");
        haptic.setTitle(R.string.los_touch_gestures_haptic_title);
        haptic.setSummary(R.string.los_touch_gestures_haptic_summary);
        haptic.setChecked(LineageSettings.System.getInt(ctx.getContentResolver(),
                LineageSettings.System.TOUCHSCREEN_GESTURE_HAPTIC_FEEDBACK, 1) != 0);
        haptic.setOnPreferenceChangeListener((p, val) -> {
            LineageSettings.System.putInt(ctx.getContentResolver(),
                    LineageSettings.System.TOUCHSCREEN_GESTURE_HAPTIC_FEEDBACK,
                    ((Boolean) val) ? 1 : 0);
            return true;
        });
        screen.addPreference(haptic);

        final CharSequence[] actionEntries = {
            getString(R.string.los_gesture_action_none),
            getString(R.string.los_gesture_action_flashlight),
            getString(R.string.los_gesture_action_camera),
            getString(R.string.los_gesture_action_browser),
            getString(R.string.los_gesture_action_dialer),
            getString(R.string.los_gesture_action_email),
            getString(R.string.los_gesture_action_messages),
            getString(R.string.los_gesture_action_play_pause),
            getString(R.string.los_gesture_action_prev_track),
            getString(R.string.los_gesture_action_next_track),
            getString(R.string.los_gesture_action_vol_down),
            getString(R.string.los_gesture_action_vol_up),
            getString(R.string.los_gesture_action_ambient),
            getString(R.string.los_gesture_action_wake),
        };
        final CharSequence[] actionValues = {
            "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13"
        };

        for (final TouchscreenGesture g : gestures) {
            ListPreference lp = new ListPreference(ctx);
            lp.setKey("los_tg_" + g.id);
            lp.setTitle(g.name);
            lp.setEntries(actionEntries);
            lp.setEntryValues(actionValues);
            int curAction = LineageSettings.System.getInt(ctx.getContentResolver(),
                    LineageSettings.System.TOUCHSCREEN_GESTURE_ACTION_PREFIX + g.id, 0);
            lp.setValue(String.valueOf(curAction));
            lp.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            lp.setOnPreferenceChangeListener((p, val) -> {
                int act = Integer.parseInt(val.toString());
                LineageSettings.System.putInt(ctx.getContentResolver(),
                        LineageSettings.System.TOUCHSCREEN_GESTURE_ACTION_PREFIX + g.id, act);
                hw.setTouchscreenGestureEnabled(g, act != 0);
                return true;
            });
            screen.addPreference(lp);
        }
    }
}
