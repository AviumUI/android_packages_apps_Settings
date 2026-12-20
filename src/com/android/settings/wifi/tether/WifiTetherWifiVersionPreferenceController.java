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

import android.content.Context;
import android.net.wifi.SoftApCapability;
import android.net.wifi.SoftApConfiguration;
import android.net.wifi.WifiManager;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.preference.ListPreference;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.overlay.FeatureFactory;
import com.android.settings.wifi.repository.WifiHotspotRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Controller for choosing the preferred Wi-Fi version used by Soft AP.
 */
public class WifiTetherWifiVersionPreferenceController extends WifiTetherBasePreferenceController
        implements WifiManager.SoftApCallback {

    public static final String PREF_KEY = "wifi_tether_wifi_version";

    private int mWifiVersion = WifiTetherSettingsStore.WIFI_VERSION_AUTO;
    private boolean mHasCapability = false;
    private boolean mIsIeee80211axSupported = false;
    private boolean mIsIeee80211beSupported = false;

    public WifiTetherWifiVersionPreferenceController(Context context,
            OnTetherConfigUpdateListener listener) {
        super(context, listener);
        if (mWifiManager != null) {
            mWifiManager.registerSoftApCallback(context.getMainExecutor(), this);
        }
    }

    @Override
    public String getPreferenceKey() {
        return PREF_KEY;
    }

    @Override
    public void updateDisplay() {
        if (mPreference == null) {
            return;
        }
        mWifiVersion = WifiTetherSettingsStore.getWifiVersion(mContext);
        if (!isVersionSupported(mWifiVersion)) {
            mWifiVersion = WifiTetherSettingsStore.WIFI_VERSION_AUTO;
        }
        ListPreference preference = (ListPreference) mPreference;
        updateEntries(preference);
        preference.setValue(String.valueOf(mWifiVersion));
        preference.setEnabled(mIsIeee80211axSupported || mIsIeee80211beSupported);
        updateSummary(preference);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        int wifiVersion = Integer.parseInt((String) newValue);
        if (!isVersionSupported(wifiVersion)) {
            updateDisplay();
            return false;
        }
        mWifiVersion = wifiVersion;
        WifiTetherSettingsStore.setWifiVersion(mContext, mWifiVersion);
        updateSummary((ListPreference) preference);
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
        mHasCapability = true;
        mIsIeee80211axSupported = softApCapability.areFeaturesSupported(
                SoftApCapability.SOFTAP_FEATURE_IEEE80211_AX);
        mIsIeee80211beSupported = softApCapability.areFeaturesSupported(
                SoftApCapability.SOFTAP_FEATURE_IEEE80211_BE);
        updateDisplay();
    }

    /**
     * Applies the selected Wi-Fi version to the Soft AP configuration.
     */
    public void setupWifiVersion(SoftApConfiguration.Builder builder) {
        if (builder == null) {
            return;
        }
        switch (mWifiVersion) {
            case WifiTetherSettingsStore.WIFI_VERSION_LEGACY:
                builder.setIeee80211axEnabled(false);
                builder.setIeee80211beEnabled(false);
                break;
            case WifiTetherSettingsStore.WIFI_VERSION_WIFI6:
                builder.setIeee80211axEnabled(mIsIeee80211axSupported);
                builder.setIeee80211beEnabled(false);
                break;
            case WifiTetherSettingsStore.WIFI_VERSION_WIFI7:
                builder.setIeee80211axEnabled(mIsIeee80211axSupported || mIsIeee80211beSupported);
                if (mIsIeee80211beSupported) {
                    builder.setIeee80211beEnabled(true);
                    upgradeSecurityForWifi7IfNeeded(builder);
                } else {
                    builder.setIeee80211beEnabled(false);
                }
                break;
            case WifiTetherSettingsStore.WIFI_VERSION_AUTO:
            default:
                if (mHasCapability) {
                    builder.setIeee80211axEnabled(mIsIeee80211axSupported);
                }
                builder.setIeee80211beEnabled(mIsIeee80211beSupported);
                break;
        }
    }

    private void upgradeSecurityForWifi7IfNeeded(SoftApConfiguration.Builder builder) {
        SoftApConfiguration config = null;
        try {
            config = builder.build();
        } catch (IllegalArgumentException | IllegalStateException e) {
            if (mWifiManager != null) {
                config = mWifiManager.getSoftApConfiguration();
            }
        }
        if (config == null) {
            return;
        }
        int securityType = config.getSecurityType();
        if (securityType != SoftApConfiguration.SECURITY_TYPE_OPEN
                && securityType != SoftApConfiguration.SECURITY_TYPE_WPA2_PSK) {
            return;
        }
        String passphrase = config.getPassphrase();
        if (TextUtils.isEmpty(passphrase) || passphrase.length() < 8) {
            WifiHotspotRepository repository = FeatureFactory.getFeatureFactory()
                    .getWifiFeatureProvider().getWifiHotspotRepository();
            passphrase = repository != null ? repository.generatePassword() : null;
            if (TextUtils.isEmpty(passphrase) || passphrase.length() < 8) {
                String uuid = UUID.randomUUID().toString();
                passphrase = uuid.substring(0, 8) + uuid.substring(9, 13);
            }
        }
        builder.setPassphrase(passphrase,
                SoftApConfiguration.SECURITY_TYPE_WPA3_SAE_TRANSITION);
    }

    private void updateEntries(ListPreference preference) {
        final List<CharSequence> entries = new ArrayList<>();
        final List<CharSequence> values = new ArrayList<>();
        addEntry(entries, values, R.string.wifi_tether_wifi_version_auto,
                WifiTetherSettingsStore.WIFI_VERSION_AUTO);
        addEntry(entries, values, R.string.wifi_tether_wifi_version_legacy,
                WifiTetherSettingsStore.WIFI_VERSION_LEGACY);
        if (mIsIeee80211axSupported) {
            addEntry(entries, values, R.string.wifi_tether_wifi_version_wifi6,
                    WifiTetherSettingsStore.WIFI_VERSION_WIFI6);
        }
        if (mIsIeee80211beSupported) {
            addEntry(entries, values, R.string.wifi_tether_wifi_version_wifi7,
                    WifiTetherSettingsStore.WIFI_VERSION_WIFI7);
        }
        preference.setEntries(entries.toArray(new CharSequence[0]));
        preference.setEntryValues(values.toArray(new CharSequence[0]));
    }

    private void addEntry(List<CharSequence> entries, List<CharSequence> values, int titleResId,
            int value) {
        entries.add(mContext.getString(titleResId));
        values.add(Integer.toString(value));
    }

    private boolean isVersionSupported(int wifiVersion) {
        return wifiVersion == WifiTetherSettingsStore.WIFI_VERSION_AUTO
                || wifiVersion == WifiTetherSettingsStore.WIFI_VERSION_LEGACY
                || (wifiVersion == WifiTetherSettingsStore.WIFI_VERSION_WIFI6
                && mIsIeee80211axSupported)
                || (wifiVersion == WifiTetherSettingsStore.WIFI_VERSION_WIFI7
                && mIsIeee80211beSupported);
    }

    private void updateSummary(ListPreference preference) {
        if (!mIsIeee80211axSupported && !mIsIeee80211beSupported) {
            preference.setSummary(R.string.wifi_tether_feature_unavailable);
            return;
        }
        switch (mWifiVersion) {
            case WifiTetherSettingsStore.WIFI_VERSION_LEGACY:
                preference.setSummary(R.string.wifi_tether_wifi_version_legacy);
                break;
            case WifiTetherSettingsStore.WIFI_VERSION_WIFI6:
                preference.setSummary(R.string.wifi_tether_wifi_version_wifi6);
                break;
            case WifiTetherSettingsStore.WIFI_VERSION_WIFI7:
                preference.setSummary(R.string.wifi_tether_wifi_version_wifi7);
                break;
            case WifiTetherSettingsStore.WIFI_VERSION_AUTO:
            default:
                preference.setSummary(R.string.wifi_tether_wifi_version_auto);
                break;
        }
    }
}
