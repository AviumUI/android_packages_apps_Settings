/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.settings.wifi.tether;

import static android.net.wifi.WifiAvailableChannel.OP_MODE_SAP;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.wifi.ScanResult;
import android.net.wifi.SoftApCapability;
import android.net.wifi.SoftApConfiguration;
import android.net.wifi.SoftApInfo;
import android.net.wifi.WifiAvailableChannel;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiScanner;
import android.util.Log;
import android.util.SparseIntArray;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.SwitchPreferenceCompat;

import com.android.settings.R;

import java.util.List;

/** Controller for enabling 5 GHz 160 MHz hotspot operation. */
public class WifiTether160MhzPreferenceController extends WifiTetherBasePreferenceController
        implements WifiManager.SoftApCallback {

    private static final String TAG = "WifiTether160MhzPref";
    public static final String PREF_KEY = "wifi_tether_5g_160mhz";

    private boolean mEnabled;
    private SoftApCapability mSoftApCapability;

    public WifiTether160MhzPreferenceController(Context context,
            OnTetherConfigUpdateListener listener) {
        super(context, listener);
        if (mWifiManager != null) {
            try {
                mWifiManager.registerSoftApCallback(context.getMainExecutor(), this);
            } catch (RuntimeException e) {
                Log.d(TAG, "Unable to register SoftApCallback for 160 MHz capability", e);
            }
        }
    }

    @Override
    public String getPreferenceKey() {
        return PREF_KEY;
    }

    @Override
    public void updateDisplay() {
        if (!(mPreference instanceof SwitchPreferenceCompat)) {
            return;
        }
        SwitchPreferenceCompat preference = (SwitchPreferenceCompat) mPreference;
        SoftApConfiguration config = mWifiManager != null
                ? mWifiManager.getSoftApConfiguration() : null;
        if (config != null) {
            // The SoftApConfiguration is the source of truth. The global setting is kept only
            // for compatibility with configurations saved by older Settings builds.
            mEnabled = is5g160MhzEnabled(config);
            if (WifiTetherSettingsStore.is5g160MhzEnabled(mContext) != mEnabled) {
                WifiTetherSettingsStore.set5g160MhzEnabled(mContext, mEnabled);
            }
        } else {
            mEnabled = WifiTetherSettingsStore.is5g160MhzEnabled(mContext);
        }
        boolean supported = has5g160MhzChannels(mWifiManager, mSoftApCapability);
        preference.setChecked(mEnabled);
        // A temporarily unavailable driver must not rewrite the saved configuration.
        // Keep an already-enabled option operable so the user can explicitly disable it.
        preference.setEnabled(supported || mEnabled);
        preference.setSummary(
                supported
                        ? R.string.wifi_tether_5g_160mhz_summary
                        : R.string.wifi_tether_5g_160mhz_unavailable);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        boolean enabled = (Boolean) newValue;
        if (enabled && !has5g160MhzChannels(mWifiManager, mSoftApCapability)) {
            updateDisplay();
            return false;
        }
        mEnabled = enabled;
        WifiTetherSettingsStore.set5g160MhzEnabled(mContext, enabled);
        if (mListener != null) {
            mListener.onTetherConfigUpdated(this);
        }
        return true;
    }

    @Override
    public void onCapabilityChanged(@NonNull SoftApCapability softApCapability) {
        updateCapability(softApCapability);
        if (mWifiManager != null) {
            mWifiManager.unregisterSoftApCallback(this);
        }
    }

    void updateCapability(@NonNull SoftApCapability softApCapability) {
        mSoftApCapability = softApCapability;
        updateDisplay();
    }

    public boolean is5g160MhzEnabled() {
        return mEnabled;
    }

    @SuppressLint("NewApi")
    static boolean is5g160MhzEnabled(SoftApConfiguration config) {
        return config != null
                && config.getMaxChannelBandwidth() == SoftApInfo.CHANNEL_WIDTH_160MHZ;
    }

    static boolean is5g160MhzChannel(int channel) {
        return (channel >= 36 && channel <= 64) || (channel >= 100 && channel <= 128);
    }

    static boolean isConfigCompatibleWith5g160Mhz(@Nullable SoftApConfiguration config) {
        if (config == null) {
            return false;
        }
        SparseIntArray channels = config.getChannels();
        if (channels.size() != 1) {
            return false;
        }
        int band = channels.keyAt(0);
        int channel = channels.valueAt(0);
        if (band != SoftApConfiguration.BAND_5GHZ) {
            return false;
        }
        return channel == 0 || is5g160MhzChannel(channel);
    }

    @SuppressLint("NewApi")
    public void setup5g160MhzMode(SoftApConfiguration.Builder builder) {
        setup5g160MhzMode(builder, null);
    }

    @SuppressLint("NewApi")
    public void setup5g160MhzMode(SoftApConfiguration.Builder builder,
            @Nullable SoftApConfiguration currentConfig) {
        if (builder == null) {
            return;
        }
        builder.setMaxChannelBandwidth(
                mEnabled ? SoftApInfo.CHANNEL_WIDTH_160MHZ : SoftApInfo.CHANNEL_WIDTH_AUTO);
        if (mEnabled) {
            SoftApConfiguration candidate = currentConfig;
            try {
                candidate = builder.build();
            } catch (IllegalArgumentException | IllegalStateException e) {
                Log.d(TAG, "Unable to inspect pending SoftApConfiguration for 160 MHz", e);
            }
            if (candidate == null || !isConfigCompatibleWith5g160Mhz(candidate)) {
                SparseIntArray channels = new SparseIntArray(1);
                channels.put(SoftApConfiguration.BAND_5GHZ, 0);
                builder.setChannels(channels);
            }
        }
    }

    static boolean has5g160MhzChannels(WifiManager wifiManager) {
        return has5g160MhzChannels(wifiManager, null);
    }

    static boolean has5g160MhzChannels(WifiManager wifiManager,
            @Nullable SoftApCapability capability) {
        if (wifiManager == null) {
            return false;
        }
        List<WifiAvailableChannel> channels = null;
        boolean querySucceeded = false;
        try {
            channels = wifiManager.getAllowedChannels(WifiScanner.WIFI_BAND_5_GHZ_WITH_DFS,
                    OP_MODE_SAP);
            querySucceeded = true;
        } catch (IllegalArgumentException | SecurityException | UnsupportedOperationException e) {
            Log.d(TAG, "Unable to query 5 GHz 160 MHz hotspot channels", e);
        }
        if (channels != null && !channels.isEmpty()) {
            for (WifiAvailableChannel channel : channels) {
                if (is160MhzChannelWidth(channel.getChannelWidth())) {
                    return true;
                }
            }
            return false;
        }
        if (capability != null) {
            boolean has5gBand = capability.areFeaturesSupported(
                    SoftApCapability.SOFTAP_FEATURE_BAND_5G_SUPPORTED);
            int[] supported5g = capability.getSupportedChannelList(
                    SoftApConfiguration.BAND_5GHZ);
            if (!has5gBand && supported5g.length == 0) {
                return false;
            }
            if (supported5g.length > 0) {
                boolean has160RangeChannel = false;
                for (int ch : supported5g) {
                    if (is5g160MhzChannel(ch)) {
                        has160RangeChannel = true;
                        break;
                    }
                }
                if (!has160RangeChannel) {
                    return false;
                }
            }
            return capability.areFeaturesSupported(
                    SoftApCapability.SOFTAP_FEATURE_IEEE80211_AX)
                    || capability.areFeaturesSupported(
                            SoftApCapability.SOFTAP_FEATURE_IEEE80211_BE);
        }
        return !querySucceeded && wifiManager.is5GHzBandSupported();
    }

    static boolean is160MhzChannelWidth(int channelWidth) {
        // 80+80 MHz is a different, non-contiguous mode and cannot satisfy a 160 MHz request.
        return channelWidth == ScanResult.CHANNEL_WIDTH_160MHZ;
    }
}
