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

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemProperties;
import android.os.storage.StorageManager;
import android.text.TextUtils;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settingslib.core.AbstractPreferenceController;
import com.android.settingslib.deviceinfo.StorageManagerVolumeProvider;
import com.android.settingslib.widget.LayoutPreference;

import java.io.File;

public class AviumDeviceInfoCardController extends AbstractPreferenceController {

    private static final String UNKNOWN = "Unknown";
    private LayoutPreference mLayoutPreference;

    public AviumDeviceInfoCardController(Context context, String key) {
        super(context);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String getPreferenceKey() {
        return "avium_device_info_card";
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

        setTextIfPresent(R.id.device_model_value, getDeviceModel());
        setTextIfPresent(R.id.processor_value, getSocModel());
        setTextIfPresent(R.id.android_version_value, Build.VERSION.RELEASE);
        setTextIfPresent(R.id.ram_value, getTotalRam());
        setTextIfPresent(R.id.storage_value, getStorageInfo());
        setTextIfPresent(R.id.system_version_value, getSystemDisplayVersion());
        setTextIfPresent(R.id.screen_resolution_value, getScreenResolution());
    }

    private void setTextIfPresent(int viewId, String value) {
        TextView view = mLayoutPreference.findViewById(viewId);
        if (view != null) {
            view.setText(value);
        }
    }

    private static boolean isValidPropValue(String value) {
        return !TextUtils.isEmpty(value) && !UNKNOWN.equalsIgnoreCase(value.trim());
    }

    private String getDeviceModel() {
        String aviumModel = SystemProperties.get("ro.avium.device.codename", "");
        if (isValidPropValue(aviumModel)) {
            return aviumModel;
        }
        String productModel = SystemProperties.get("ro.product.model", "");
        if (isValidPropValue(productModel)) {
            return productModel;
        }
        return !TextUtils.isEmpty(Build.MODEL) ? Build.MODEL : UNKNOWN;
    }

    private String getSocModel() {
        String aviumSoc = SystemProperties.get("ro.avium.soc.model", "");
        if (isValidPropValue(aviumSoc)) {
            return aviumSoc;
        }
        String socModel = SystemProperties.get("ro.soc.model", "");
        if (isValidPropValue(socModel)) {
            return socModel;
        }
        if (isValidPropValue(Build.SOC_MODEL)) {
            return Build.SOC_MODEL;
        }
        String boardPlatform = SystemProperties.get("ro.board.platform", "");
        if (isValidPropValue(boardPlatform)) {
            return boardPlatform;
        }
        return UNKNOWN;
    }

    private String getTotalRam() {
        ActivityManager actManager =
                (ActivityManager) mContext.getSystemService(Context.ACTIVITY_SERVICE);
        if (actManager == null) {
            return UNKNOWN;
        }
        ActivityManager.MemoryInfo memInfo = new ActivityManager.MemoryInfo();
        actManager.getMemoryInfo(memInfo);
        double totalRamGbDecimal = memInfo.totalMem / 1_000_000_000d;

        final int[] buckets = new int[] { 1, 2, 3, 4, 6, 8, 10, 12, 16, 24, 32 };
        int best = buckets[0];
        double bestDiff = Double.MAX_VALUE;
        for (int b : buckets) {
            double diff = Math.abs(totalRamGbDecimal - b);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = b;
            }
        }
        return best + " GB";
    }

    private String getStorageInfo() {
        try {
            long totalBytes = 0L;
            StorageManager sm = mContext.getSystemService(StorageManager.class);
            if (sm != null) {
                StorageManagerVolumeProvider smvp = new StorageManagerVolumeProvider(sm);
                totalBytes = smvp.getPrimaryStorageSize();
            }

            if (totalBytes <= 0) {
                File totalPath = Environment.getDataDirectory();
                StatFs totalStat = new StatFs(totalPath.getPath());
                totalBytes = totalStat.getBlockSizeLong() * totalStat.getBlockCountLong();
            }

            File path = Environment.getDataDirectory();
            StatFs stat = new StatFs(path.getPath());
            long freeBytes = stat.getAvailableBytes();

            long totalG = Math.round(totalBytes / 1_000_000_000d);
            long freeG = (long) Math.floor(freeBytes / 1_000_000_000d);
            if (freeG < 0) freeG = 0;
            long usedG = Math.max(0L, totalG - freeG);

            return usedG + "/" + totalG + "G";
        } catch (Exception e) {
            return UNKNOWN;
        }
    }

    private String getSystemDisplayVersion() {
        String displayVer = SystemProperties.get("ro.avium.display.version", "");
        if (isValidPropValue(displayVer)) {
            return displayVer;
        }
        String aviumVer = SystemProperties.get("ro.avium.version", "");
        if (isValidPropValue(aviumVer)) {
            return aviumVer;
        }
        return !TextUtils.isEmpty(Build.DISPLAY) ? Build.DISPLAY : UNKNOWN;
    }

    private String getScreenResolution() {
        try {
            WindowManager wm = mContext.getSystemService(WindowManager.class);
            if (wm != null) {
                Rect bounds = wm.getMaximumWindowMetrics().getBounds();
                int longEdge = Math.max(bounds.width(), bounds.height());
                int shortEdge = Math.min(bounds.width(), bounds.height());
                if (longEdge > 0 && shortEdge > 0) {
                    return longEdge + " x " + shortEdge;
                }
            }
        } catch (Exception e) {
            // Fall through to UNKNOWN
        }
        return UNKNOWN;
    }
}
