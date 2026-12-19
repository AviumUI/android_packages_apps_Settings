/*
 * Copyright (C) 2022 Project Kaleidoscope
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

package com.android.settings.media;

import static android.app.slice.Slice.EXTRA_RANGE_VALUE;

import static com.android.settings.slices.CustomSliceRegistry.APP_VOLUME_SLICE_URI;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.AppVolume;
import android.media.AudioManager;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import androidx.core.graphics.drawable.IconCompat;
import androidx.slice.Slice;
import androidx.slice.builders.ListBuilder;
import androidx.slice.builders.ListBuilder.InputRangeBuilder;
import androidx.slice.builders.SliceAction;

import com.android.settings.R;
import com.android.settings.Utils;
import com.android.settings.slices.CustomSliceable;
import com.android.settings.slices.SliceBroadcastReceiver;

import java.util.LinkedHashMap;
import java.util.Map;

public class AppVolumeSlice implements CustomSliceable {

    private static final String TAG = "AppVolumeSlice";
    private static final String PACKAGE_NAME = "package_name";
    private static final int ICON_FALLBACK_SIZE_PX = 96;

    private final Context mContext;
    private final AudioManager mAudioManager;

    public AppVolumeSlice(Context context) {
        mContext = context;
        mAudioManager = context.getSystemService(AudioManager.class);
    }

    @Override
    public void onNotifyChange(Intent intent) {
        final int newPosition = intent.getIntExtra(EXTRA_RANGE_VALUE, -1);
        final String packageName = intent.getStringExtra(PACKAGE_NAME);
        if (!TextUtils.isEmpty(packageName) && newPosition >= 0) {
            final int clamped = Math.max(0, Math.min(100, newPosition));
            if (clamped > 0) {
                mAudioManager.setAppMute(packageName, false);
            }
            mAudioManager.setAppVolume(packageName, clamped / 100.0f);
            mContext.getContentResolver().notifyChange(getUri(), null);
        }
    }

    @Override
    public Slice getSlice() {
        final ListBuilder listBuilder = new ListBuilder(mContext, getUri(), ListBuilder.INFINITY)
                .setAccentColor(COLOR_NOT_TINTED);

        // Deduplicate by package name, preferring active tracks.
        final Map<String, AppVolume> appVols = new LinkedHashMap<>();
        for (AppVolume vol : mAudioManager.listAppVolumes()) {
            if (!vol.isActive()) {
                continue;
            }
            final String pkg = vol.getPackageName();
            if (!TextUtils.isEmpty(pkg) && !appVols.containsKey(pkg)) {
                appVols.put(pkg, vol);
            }
        }
        if (appVols.isEmpty()) {
            Log.d(TAG, "No active tracks");
            return listBuilder.build();
        }

        for (AppVolume vol : appVols.values()) {
            final String packageName = vol.getPackageName();
            final CharSequence label = Utils.getApplicationLabel(mContext, packageName);
            final CharSequence appName = TextUtils.isEmpty(label) ? packageName : label;
            final IconCompat icon = getApplicationIcon(packageName);
            final SliceAction primarySliceAction = SliceAction.create(
                    getBroadcastIntent(mContext), icon, ListBuilder.ICON_IMAGE, appName);
            final int value = vol.isMuted()
                    ? 0
                    : Math.round(Math.max(0f, Math.min(1f, vol.getVolume())) * 100f);
            listBuilder.addInputRange(new InputRangeBuilder()
                    .setTitleItem(icon, ListBuilder.ICON_IMAGE)
                    .setTitle(appName)
                    .setInputAction(getSliderInputAction(packageName))
                    .setMax(100)
                    .setValue(value)
                    .setPrimaryAction(primarySliceAction));
        }
        return listBuilder.build();
    }

    private IconCompat getApplicationIcon(String packageName) {
        final PackageManager pm = mContext.getPackageManager();
        Drawable drawable;
        try {
            final ApplicationInfo ai =
                    pm.getApplicationInfo(packageName, PackageManager.MATCH_ANY_USER);
            drawable = pm.getApplicationIcon(ai);
        } catch (PackageManager.NameNotFoundException e) {
            Log.e(TAG, "Failed to get icon of " + packageName, e);
            drawable = pm.getDefaultActivityIcon();
        }
        return IconCompat.createWithBitmap(drawableToBitmap(drawable));
    }

    private static Bitmap drawableToBitmap(Drawable drawable) {
        if (drawable instanceof BitmapDrawable bitmapDrawable) {
            final Bitmap bitmap = bitmapDrawable.getBitmap();
            if (bitmap != null) {
                return bitmap;
            }
        }
        final int width = drawable.getIntrinsicWidth() > 0
                ? drawable.getIntrinsicWidth() : ICON_FALLBACK_SIZE_PX;
        final int height = drawable.getIntrinsicHeight() > 0
                ? drawable.getIntrinsicHeight() : ICON_FALLBACK_SIZE_PX;
        final Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        final Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        drawable.draw(canvas);
        return bitmap;
    }

    private PendingIntent getSliderInputAction(String packageName) {
        final int requestCode = packageName.hashCode();
        final Intent intent = new Intent(getUri().toString())
                .setData(getUri())
                .putExtra(PACKAGE_NAME, packageName)
                .setClass(mContext, SliceBroadcastReceiver.class);
        return PendingIntent.getBroadcast(mContext, requestCode, intent,
                PendingIntent.FLAG_MUTABLE);
    }

    @Override
    public Uri getUri() {
        return APP_VOLUME_SLICE_URI;
    }

    @Override
    public Intent getIntent() {
        return null;
    }

    @Override
    public int getSliceHighlightMenuRes() {
        return R.string.menu_key_sound;
    }
}
