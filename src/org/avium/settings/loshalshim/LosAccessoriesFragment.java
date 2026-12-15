/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.app.settings.SettingsEnums;
import android.content.Context;
import android.os.Bundle;
import android.os.RemoteException;

import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;
import com.android.settings.SettingsPreferenceFragment;

import org.avium.loshalshim.accessories.AccessoriesInterface;
import org.avium.loshalshim.accessories.AccessoryInfo;
import org.avium.loshalshim.accessories.AccessoryStatus;
import org.avium.loshalshim.accessories.BatteryInfo;
import org.avium.loshalshim.accessories.IAccessory;

public class LosAccessoriesFragment extends SettingsPreferenceFragment {
    @Override
    public int getMetricsCategory() {
        return SettingsEnums.PAGE_UNKNOWN;
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requireActivity().setTitle(R.string.los_accessories_title);
        final Context ctx = requireContext();
        final AccessoriesInterface ai = AccessoriesInterface.getInstance(ctx);
        if (ai == null || !ai.checkService()) {
            finish();
            return;
        }

        PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(ctx);
        setPreferenceScreen(screen);

        IAccessory[] list = ai.getAccessories();
        if (list == null || list.length == 0) {
            Preference empty = new Preference(ctx);
            empty.setTitle(R.string.los_accessories_empty);
            empty.setSelectable(false);
            screen.addPreference(empty);
            return;
        }

        for (final IAccessory acc : list) {
            try {
                AccessoryInfo info = acc.getAccessoryInfo();
                if (info == null) continue;
                String title = (info.displayName != null && !info.displayName.isEmpty())
                        ? info.displayName : info.id;
                StringBuilder summary = new StringBuilder();
                if (info.batteryInfo != null
                        && info.batteryInfo.levelPercentage != BatteryInfo.BATTERY_LEVEL_UNKNOWN) {
                    summary.append(info.batteryInfo.levelPercentage).append("%");
                }
                if (info.firmwareVersion != null && !info.firmwareVersion.isEmpty()) {
                    if (summary.length() > 0) summary.append(" • ");
                    summary.append("FW ").append(info.firmwareVersion);
                }
                String summaryText = summary.length() > 0 ? summary.toString() : info.id;

                if (info.supportsToggling) {
                    SwitchPreferenceCompat sw = new SwitchPreferenceCompat(ctx);
                    sw.setTitle(title);
                    sw.setSummary(summaryText);
                    sw.setChecked(info.status == AccessoryStatus.ENABLED);
                    sw.setOnPreferenceChangeListener((p, val) -> {
                        try {
                            acc.setEnabled((Boolean) val);
                            return true;
                        } catch (RemoteException e) {
                            return false;
                        }
                    });
                    screen.addPreference(sw);
                } else {
                    Preference p = new Preference(ctx);
                    p.setTitle(title);
                    p.setSummary(summaryText);
                    p.setSelectable(false);
                    screen.addPreference(p);
                }
            } catch (RemoteException ignored) {
            }
        }
    }
}
