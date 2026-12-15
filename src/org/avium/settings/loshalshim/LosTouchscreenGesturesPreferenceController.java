/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.content.Context;

import com.android.settings.core.BasePreferenceController;

import org.avium.loshalshim.hardware.LineageHardwareManager;
import org.avium.loshalshim.hardware.TouchscreenGesture;

public class LosTouchscreenGesturesPreferenceController extends BasePreferenceController {
    public LosTouchscreenGesturesPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        try {
            LineageHardwareManager hw = LineageHardwareManager.getInstance(mContext);
            if (hw.isSupported(LineageHardwareManager.FEATURE_TOUCHSCREEN_GESTURES)) {
                TouchscreenGesture[] gestures = hw.getTouchscreenGestures();
                if (gestures != null && gestures.length > 0) {
                    return AVAILABLE;
                }
            }
        } catch (Throwable ignored) {
        }
        return UNSUPPORTED_ON_DEVICE;
    }
}
