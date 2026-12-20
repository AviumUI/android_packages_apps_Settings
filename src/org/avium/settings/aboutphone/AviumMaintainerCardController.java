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

package org.avium.settings.aboutphone;

import android.content.Context;
import android.os.SystemProperties;
import android.text.TextUtils;
import android.widget.TextView;

import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settingslib.core.AbstractPreferenceController;
import com.android.settingslib.widget.LayoutPreference;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

public class AviumMaintainerCardController extends AbstractPreferenceController {

    private static final String UNKNOWN = "Unknown";
    private static final String PROC_VERSION_PATH = "/proc/version";
    private LayoutPreference mLayoutPreference;

    public AviumMaintainerCardController(Context context, String key) {
        super(context);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String getPreferenceKey() {
        return "avium_maintainer_card";
    }

    @Override
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);
        mLayoutPreference = screen.findPreference(getPreferenceKey());
        if (mLayoutPreference != null) {
            updateState(mLayoutPreference);
        }
    }

    @Override
    public void updateState(Preference preference) {
        if (mLayoutPreference == null) {
            return;
        }

        String maintainer = SystemProperties.get("ro.avium.maintainer", "");
        if (TextUtils.isEmpty(maintainer)) {
            maintainer = UNKNOWN;
        }
        TextView maintainerView = mLayoutPreference.findViewById(R.id.maintainer_value);
        if (maintainerView != null) {
            maintainerView.setText(maintainer);
        }

        TextView kernelView = mLayoutPreference.findViewById(R.id.kernel_value);
        if (kernelView != null) {
            kernelView.setText(getKernelVersion());
        }

        TextView officialView = mLayoutPreference.findViewById(R.id.is_official_value);
        if (officialView != null) {
            officialView.setText(getOfficialStatus());
        }
    }

    private String getKernelVersion() {
        try (BufferedReader reader = new BufferedReader(new FileReader(PROC_VERSION_PATH))) {
            String line = reader.readLine();
            if (line != null) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length >= 3) {
                    return parts[2];
                }
            }
        } catch (IOException e) {
            // Fall through to UNKNOWN
        }
        return UNKNOWN;
    }

    private String getOfficialStatus() {
        return SystemProperties.getBoolean("ro.avium.is_official", false) ? "Official" : "Unofficial";
    }
}
