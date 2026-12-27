/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.text.TextUtils;

import androidx.preference.Preference;

import com.android.settings.core.BasePreferenceController;

/**
 * Lightweight zero-dependency availability controller that checks whether the
 * corresponding Activity inside the standalone {@code com.avium.loshalshim} APEX
 * is enabled for this device's hardware.
 */
public class LosHalShimEntryController extends BasePreferenceController {
    private static final String APEX_UI_PKG = "org.avium.loshalshim.settings";
    private final String mTargetClass;

    public LosHalShimEntryController(Context context, String key) {
        super(context, key);
        if (key == null) {
            mTargetClass = null;
            return;
        }
        switch (key) {
            case "los_livedisplay":
                mTargetClass = APEX_UI_PKG + ".LiveDisplayActivity";
                break;
            case "los_charging_control":
                mTargetClass = APEX_UI_PKG + ".ChargingControlActivity";
                break;
            case "los_powershare":
                mTargetClass = APEX_UI_PKG + ".PowerShareActivity";
                break;
            case "los_touchscreen_gestures":
                mTargetClass = APEX_UI_PKG + ".TouchGesturesActivity";
                break;
            case "los_accessories":
                mTargetClass = APEX_UI_PKG + ".AccessoriesActivity";
                break;
            default:
                mTargetClass = null;
                break;
        }
    }

    @Override
    public int getAvailabilityStatus() {
        if (mTargetClass == null) {
            return UNSUPPORTED_ON_DEVICE;
        }
        final PackageManager pm = mContext.getPackageManager();
        if (pm == null) {
            return UNSUPPORTED_ON_DEVICE;
        }
        final Intent intent = new Intent().setClassName(APEX_UI_PKG, mTargetClass);
        return pm.resolveActivity(intent, 0) != null
                ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public boolean handlePreferenceTreeClick(Preference preference) {
        if (preference == null || !TextUtils.equals(preference.getKey(), getPreferenceKey())) {
            return false;
        }
        if (getAvailabilityStatus() != AVAILABLE) {
            preference.setVisible(false);
            return true;
        }
        return false;
    }
}
