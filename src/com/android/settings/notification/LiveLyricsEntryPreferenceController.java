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

package com.android.settings.notification;

import android.content.Context;
import android.os.UserHandle;
import android.provider.Settings;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

/** Entry controller inside LiveNotificationsSettings showing current Status Bar Lyrics state. */
public class LiveLyricsEntryPreferenceController extends BasePreferenceController {

    public LiveLyricsEntryPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        return AVAILABLE;
    }

    @Override
    public CharSequence getSummary() {
        final boolean enabled = Settings.Secure.getIntForUser(
                mContext.getContentResolver(),
                LiveLyricsMainSwitchPreferenceController.SETTING_KEY,
                1,
                UserHandle.myUserId()) == 1;
        return mContext.getText(
                enabled ? R.string.live_lyrics_summary_on : R.string.live_lyrics_summary_off);
    }
}
