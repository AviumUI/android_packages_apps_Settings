/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.content.Context;

import androidx.preference.ListPreference;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

import org.avium.loshalshim.health.HealthInterface;

import java.util.ArrayList;
import java.util.List;

public class LosFastChargePreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceChangeListener {
    public LosFastChargePreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        try {
            HealthInterface hi = HealthInterface.getInstance(mContext);
            if (hi != null && hi.isFastChargeSupported()) {
                int[] modes = hi.getSupportedFastChargeModes();
                if (modes != null && modes.length > 1) {
                    return AVAILABLE;
                }
            }
        } catch (Throwable ignored) {
        }
        return UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public void updateState(Preference preference) {
        if (!(preference instanceof ListPreference)) return;
        HealthInterface hi = HealthInterface.getInstance(mContext);
        if (hi == null || !hi.isFastChargeSupported()) return;
        int[] modes = hi.getSupportedFastChargeModes();
        if (modes == null || modes.length == 0) return;

        List<CharSequence> entries = new ArrayList<>();
        List<CharSequence> values = new ArrayList<>();
        for (int m : modes) {
            if (m == 1) {
                entries.add(mContext.getString(R.string.los_fast_charge_normal));
            } else if (m == 2) {
                entries.add(mContext.getString(R.string.los_fast_charge_fast));
            } else {
                entries.add(mContext.getString(R.string.los_fast_charge_super_fast));
            }
            values.add(String.valueOf(m));
        }
        ListPreference lp = (ListPreference) preference;
        lp.setEntries(entries.toArray(new CharSequence[0]));
        lp.setEntryValues(values.toArray(new CharSequence[0]));
        lp.setValue(String.valueOf(hi.getFastChargeMode()));
        lp.setSummary(lp.getEntry());
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        HealthInterface hi = HealthInterface.getInstance(mContext);
        if (hi == null) return false;
        int mode = Integer.parseInt(newValue.toString());
        boolean ok = hi.setFastChargeMode(mode);
        if (ok && preference instanceof ListPreference) {
            ListPreference lp = (ListPreference) preference;
            lp.setValue(newValue.toString());
            lp.setSummary(lp.getEntry());
        }
        return ok;
    }
}
