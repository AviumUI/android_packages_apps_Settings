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

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.widget.ImageView;

import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settingslib.core.AbstractPreferenceController;
import com.android.settingslib.utils.ThreadUtils;
import com.android.settingslib.widget.LayoutPreference;

import java.lang.ref.WeakReference;

public class AviumHeaderController extends AbstractPreferenceController {

    private static final String TAG = "AviumHeaderController";
    private static final float BLUR_RADIUS_DP = 16f;
    private LayoutPreference mLayoutPreference;

    public AviumHeaderController(Context context, String key) {
        super(context);
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String getPreferenceKey() {
        return "avium_header";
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
        ImageView wallpaperImageView = mLayoutPreference.findViewById(R.id.wallpaper_blur_image);
        if (wallpaperImageView == null) {
            return;
        }
        final float density = mContext.getResources().getDisplayMetrics().density;
        final float blurRadiusPx = BLUR_RADIUS_DP * density;
        wallpaperImageView.setRenderEffect(
                RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP));

        final Context appContext = mContext.getApplicationContext();
        final WeakReference<ImageView> imageViewRef = new WeakReference<>(wallpaperImageView);
        ThreadUtils.postOnBackgroundThread(() -> {
            Drawable wallpaperDrawable = null;
            try {
                WallpaperManager wallpaperManager = WallpaperManager.getInstance(appContext);
                if (wallpaperManager != null) {
                    wallpaperDrawable = wallpaperManager.getFastDrawable();
                    if (wallpaperDrawable == null) {
                        wallpaperDrawable = wallpaperManager.getDrawable();
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to load wallpaper for About Phone header", e);
            }
            final Drawable resolved = wallpaperDrawable;
            ThreadUtils.postOnMainThread(() -> {
                ImageView target = imageViewRef.get();
                if (target != null && resolved != null) {
                    target.setImageDrawable(resolved);
                }
            });
        });
    }
}
