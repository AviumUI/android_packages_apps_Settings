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

package com.android.settings.preferences;

import android.content.ContentResolver;
import android.content.Context;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceDataStore;
import androidx.preference.SwitchPreferenceCompat;

/**
 * A {@link SwitchPreferenceCompat} backed directly by {@link Settings.System} for the current user.
 */
public class SystemSettingSwitchPreference extends SwitchPreferenceCompat {

    private static final class SystemSettingsStore extends PreferenceDataStore {
        private final ContentResolver mContentResolver;

        SystemSettingsStore(@NonNull ContentResolver contentResolver) {
            mContentResolver = contentResolver;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            return Settings.System.getIntForUser(
                    mContentResolver, key, defValue ? 1 : 0, UserHandle.USER_CURRENT) != 0;
        }

        @Override
        public void putBoolean(String key, boolean value) {
            Settings.System.putIntForUser(
                    mContentResolver, key, value ? 1 : 0, UserHandle.USER_CURRENT);
        }
    }

    public SystemSettingSwitchPreference(@NonNull Context context, @Nullable AttributeSet attrs,
            int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        setPreferenceDataStore(new SystemSettingsStore(context.getContentResolver()));
    }

    public SystemSettingSwitchPreference(@NonNull Context context, @Nullable AttributeSet attrs,
            int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setPreferenceDataStore(new SystemSettingsStore(context.getContentResolver()));
    }

    public SystemSettingSwitchPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setPreferenceDataStore(new SystemSettingsStore(context.getContentResolver()));
    }

    public SystemSettingSwitchPreference(@NonNull Context context) {
        super(context);
        setPreferenceDataStore(new SystemSettingsStore(context.getContentResolver()));
    }

    @Override
    protected void onSetInitialValue(Object defaultValue) {
        final boolean def = defaultValue instanceof Boolean ? (Boolean) defaultValue : false;
        setChecked(getPersistedBoolean(def));
    }
}
