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
 * Base App Info preference controller for opening per-app clipboard read/write permissions
 * in AviumPermission.
 */
public class AppClipboardPreferenceController extends AppInfoPreferenceControllerBase {

    private static final String TAG = "AppClipboardPrefCtrl";
    private static final String PERMISSION_PACKAGE = "org.avium.permission";
    private static final String CLIPBOARD_READ_ACTIVITY =
            "org.avium.permission.ui.clipboard.AppClipboardReadPermissionAlias";
    private static final String CLIPBOARD_WRITE_ACTIVITY =
            "org.avium.permission.ui.clipboard.AppClipboardWritePermissionAlias";
    private static final String KEY_WRITE = "avium_clipboard_write_access";

    private final int mOp;

    public AppClipboardPreferenceController(Context context, String key) {
        this(context, key, KEY_WRITE.equals(key)
                ? ClipboardAccessManager.OP_WRITE
                : ClipboardAccessManager.OP_READ);
    }

    protected AppClipboardPreferenceController(Context context, String key, int op) {
        super(context, key);
        mOp = op;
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
        if (resolveLaunchUserId(buildLaunchIntent(appInfo.packageName, userId, mOp), userId)
                == UserHandle.USER_NULL) {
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
            return policyLabel(manager.getPolicy(appInfo.packageName, mOp, userId));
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
            final Intent intent = buildLaunchIntent(appInfo.packageName, userId, mOp);
            final int launchUserId = resolveLaunchUserId(intent, userId);
            if (launchUserId == UserHandle.USER_NULL) {
                return false;
            }
            mContext.startActivityAsUser(intent, UserHandle.of(launchUserId));
            return true;
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to open clipboard management for " + appInfo.packageName, e);
            return false;
        }
    }

    private int resolveLaunchUserId(Intent intent, int targetUserId) {
        if (mContext.getPackageManager().resolveActivityAsUser(intent, 0, targetUserId) != null) {
            return targetUserId;
        }
        final int myUserId = UserHandle.myUserId();
        if (myUserId != targetUserId
                && mContext.getPackageManager().resolveActivityAsUser(intent, 0, myUserId)
                        != null) {
            return myUserId;
        }
        return UserHandle.USER_NULL;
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

    private static Intent buildLaunchIntent(String packageName, int userId, int op) {
        final Intent intent = new Intent();
        final String activityClass = op == ClipboardAccessManager.OP_WRITE
                ? CLIPBOARD_WRITE_ACTIVITY
                : CLIPBOARD_READ_ACTIVITY;
        intent.setComponent(new ComponentName(PERMISSION_PACKAGE, activityClass));
        intent.putExtra(ClipboardAccessManager.EXTRA_PACKAGE_NAME, packageName);
        intent.putExtra(ClipboardAccessManager.EXTRA_USER_ID, userId);
        intent.putExtra(ClipboardAccessManager.EXTRA_OP, op);
        return intent;
    }

    public static final class Read extends AppClipboardPreferenceController {
        public Read(Context context, String key) {
            super(context, key, ClipboardAccessManager.OP_READ);
        }
    }

    public static final class Write extends AppClipboardPreferenceController {
        public Write(Context context, String key) {
            super(context, key, ClipboardAccessManager.OP_WRITE);
        }
    }
}
