/*
 * Copyright (C) 2026 The AviumUI Project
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

package com.android.settings.applications.appinfo;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.UserHandle;
import android.text.TextUtils;
import android.util.Log;

import androidx.preference.Preference;

import com.android.settings.R;

import org.avium.app.ClipboardAccessManager;

/**
 * App Info preference controller for opening per-app clipboard permissions in AviumPermission.
 */
public class AppClipboardPreferenceController extends AppInfoPreferenceControllerBase {

    private static final String TAG = "AppClipboardPrefCtrl";
    private static final String PERMISSION_PACKAGE = "org.avium.permission";
    private static final String CLIPBOARD_ACTIVITY =
            "org.avium.permission.ui.clipboard.AppClipboardPermissionActivity";

    public AppClipboardPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        final ApplicationInfo appInfo = getApplicationInfo();
        if (appInfo == null || appInfo.isInstantApp()) {
            return CONDITIONALLY_UNAVAILABLE;
        }
        final ClipboardAccessManager manager =
                mContext.getSystemService(ClipboardAccessManager.class);
        if (manager == null) {
            return CONDITIONALLY_UNAVAILABLE;
        }
        final int userId = UserHandle.getUserId(appInfo.uid);
        if (mContext.getPackageManager().resolveActivityAsUser(
                buildLaunchIntent(appInfo.packageName, userId), 0, userId) == null) {
            return CONDITIONALLY_UNAVAILABLE;
        }
        try {
            return manager.isCoreExemptPackage(appInfo.packageName, userId)
                    ? CONDITIONALLY_UNAVAILABLE
                    : AVAILABLE;
        } catch (RuntimeException e) {
            return CONDITIONALLY_UNAVAILABLE;
        }
    }

    @Override
    public CharSequence getSummary() {
        final ApplicationInfo appInfo = getApplicationInfo();
        final ClipboardAccessManager manager =
                mContext.getSystemService(ClipboardAccessManager.class);
        if (appInfo == null || manager == null) {
            return "";
        }
        final int userId = UserHandle.getUserId(appInfo.uid);
        final boolean isSys = (appInfo.flags
                & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
        try {
            if (isSys && !manager.isSystemAppManaged(appInfo.packageName, userId)) {
                return mContext.getString(R.string.avium_clipboard_access_system_default);
            }
            final String readPolicy = policyLabel(manager.getPolicy(
                    appInfo.packageName, ClipboardAccessManager.OP_READ, userId));
            final String writePolicy = policyLabel(manager.getPolicy(
                    appInfo.packageName, ClipboardAccessManager.OP_WRITE, userId));
            return mContext.getString(
                    R.string.avium_clipboard_access_summary_format, readPolicy, writePolicy);
        } catch (RuntimeException e) {
            return "";
        }
    }

    @Override
    public boolean handlePreferenceTreeClick(Preference preference) {
        if (!TextUtils.equals(preference.getKey(), mPreferenceKey)) {
            return false;
        }
        final ApplicationInfo appInfo = getApplicationInfo();
        if (appInfo == null) {
            return false;
        }
        try {
            final int userId = UserHandle.getUserId(appInfo.uid);
            mContext.startActivityAsUser(
                    buildLaunchIntent(appInfo.packageName, userId),
                    UserHandle.getUserHandleForUid(appInfo.uid));
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to open clipboard management for " + appInfo.packageName, e);
            return false;
        }
    }

    private ApplicationInfo getApplicationInfo() {
        if (mParent != null) {
            final PackageInfo pkgInfo = mParent.getPackageInfo();
            if (pkgInfo != null && pkgInfo.applicationInfo != null) {
                return pkgInfo.applicationInfo;
            }
        }
        return mAppEntry != null ? mAppEntry.info : null;
    }

    private String policyLabel(int mode) {
        switch (mode) {
            case ClipboardAccessManager.MODE_ALLOW_ALWAYS:
                return mContext.getString(R.string.avium_clipboard_policy_allow_always);
            case ClipboardAccessManager.MODE_ALLOW_FOREGROUND:
                return mContext.getString(R.string.avium_clipboard_policy_allow_foreground);
            case ClipboardAccessManager.MODE_ALLOW_TEMPORARY:
                return mContext.getString(R.string.avium_clipboard_policy_allow_temporary);
            case ClipboardAccessManager.MODE_DENY_ALWAYS:
                return mContext.getString(R.string.avium_clipboard_policy_deny_always);
            default:
                return mContext.getString(R.string.avium_clipboard_policy_ask);
        }
    }

    private static Intent buildLaunchIntent(String packageName, int userId) {
        final Intent intent = new Intent();
        intent.setComponent(new ComponentName(PERMISSION_PACKAGE, CLIPBOARD_ACTIVITY));
        intent.putExtra(ClipboardAccessManager.EXTRA_PACKAGE_NAME, packageName);
        intent.putExtra(ClipboardAccessManager.EXTRA_USER_ID, userId);
        return intent;
    }
}
