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

package com.android.settings.datausage;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pie chart used by data usage pages to show selected range distribution. */
public class DataUsagePieChartView extends View {

    private static final int[] SLICE_COLOR_RES_IDS = {
            com.android.settingslib.widget.theme.R.color.settingslib_materialColorPrimary,
            com.android.settingslib.widget.theme.R.color.settingslib_materialColorTertiary,
            com.android.settingslib.widget.theme.R.color.settingslib_materialColorSecondary,
            com.android.settingslib.widget.theme.R.color.settingslib_materialColorPrimaryContainer,
            com.android.settingslib.widget.theme.R.color.settingslib_materialColorTertiaryContainer,
            com.android.settingslib.widget.theme.R.color.settingslib_materialColorSecondaryContainer,
            com.android.settingslib.widget.theme.R.color.settingslib_materialColorError,
            com.android.settingslib.widget.theme.R.color.settingslib_materialColorOutline,
    };

    private final int[] mSliceColors;
    private final Paint mSlicePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mHolePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mCenterTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mSubtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mPieBounds = new RectF();

    private List<Slice> mSlices = Collections.emptyList();
    private CharSequence mCenterText = "";
    private CharSequence mSubtitle = "";

    public DataUsagePieChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mSliceColors = new int[SLICE_COLOR_RES_IDS.length];
        for (int i = 0; i < SLICE_COLOR_RES_IDS.length; i++) {
            mSliceColors[i] = context.getColor(SLICE_COLOR_RES_IDS[i]);
        }

        int textColor = context.getColor(
                com.android.settingslib.widget.theme.R.color.settingslib_materialColorOnSurface);
        int secondaryTextColor = context.getColor(
                com.android.settingslib.widget.theme.R.color
                        .settingslib_materialColorOnSurfaceVariant);
        int trackColor = context.getColor(
                com.android.settingslib.widget.theme.R.color
                        .settingslib_materialColorSurfaceContainerHighest);
        int holeColor = context.getColor(
                com.android.settingslib.widget.theme.R.color
                        .settingslib_materialColorSurfaceContainer);

        mTrackPaint.setStyle(Paint.Style.FILL);
        mTrackPaint.setColor(trackColor);
        mHolePaint.setStyle(Paint.Style.FILL);
        mHolePaint.setColor(holeColor);
        mCenterTextPaint.setColor(textColor);
        mCenterTextPaint.setTextAlign(Paint.Align.CENTER);
        mCenterTextPaint.setTypeface(Typeface.create(Typeface.DEFAULT, 600, false));
        mCenterTextPaint.setTextSize(sp(22));
        mSubtitlePaint.setColor(secondaryTextColor);
        mSubtitlePaint.setTextAlign(Paint.Align.CENTER);
        mSubtitlePaint.setTextSize(sp(12));
    }

    public void setSlices(@Nullable List<Slice> slices) {
        mSlices = slices == null ? Collections.emptyList() : new ArrayList<>(slices);
        invalidate();
    }

    public void setCenterText(@Nullable CharSequence centerText) {
        mCenterText = centerText == null ? "" : centerText;
        invalidate();
    }

    public void setSubtitle(@Nullable CharSequence subtitle) {
        mSubtitle = subtitle == null ? "" : subtitle;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int paddingLeft = getPaddingLeft();
        int paddingRight = getPaddingRight();
        int width = getWidth() - paddingLeft - paddingRight;
        int height = getHeight() - getPaddingTop() - getPaddingBottom();
        if (width <= 0 || height <= 0) {
            return;
        }

        float diameter = Math.min(width, height) - dp(8);
        if (diameter <= 0f) {
            return;
        }
        float left = paddingLeft + (width - diameter) / 2f;
        float top = getPaddingTop() + (height - diameter) / 2f;
        mPieBounds.set(left, top, left + diameter, top + diameter);

        long total = getTotalUsage();
        if (total <= 0L) {
            canvas.drawOval(mPieBounds, mTrackPaint);
        } else {
            float startAngle = -90f;
            for (int i = 0; i < mSlices.size(); i++) {
                Slice slice = mSlices.get(i);
                if (slice.value <= 0L) {
                    continue;
                }
                float sweepAngle = (slice.value * 360f) / total;
                mSlicePaint.setColor(mSliceColors[i % mSliceColors.length]);
                canvas.drawArc(mPieBounds, startAngle, sweepAngle, true, mSlicePaint);
                startAngle += sweepAngle;
            }
        }

        float centerX = mPieBounds.centerX();
        float centerY = mPieBounds.centerY();
        canvas.drawCircle(centerX, centerY, diameter * 0.28f, mHolePaint);
        drawCenteredText(canvas, mCenterText, centerY - dp(2), mCenterTextPaint, diameter * 0.52f);
        if (!TextUtils.isEmpty(mSubtitle)) {
            drawCenteredText(canvas, mSubtitle, centerY + dp(18), mSubtitlePaint, diameter * 0.56f);
        }
    }

    private long getTotalUsage() {
        long total = 0L;
        for (Slice slice : mSlices) {
            total += Math.max(0L, slice.value);
        }
        return total;
    }

    private void drawCenteredText(
            Canvas canvas, CharSequence text, float baseline, Paint paint, float maxWidth) {
        if (TextUtils.isEmpty(text)) {
            return;
        }
        String value = text.toString();
        float originalSize = paint.getTextSize();
        float minSize = sp(10);
        while (paint.measureText(value) > maxWidth && paint.getTextSize() > minSize) {
            paint.setTextSize(paint.getTextSize() - 1f);
        }
        canvas.drawText(value, mPieBounds.centerX(), baseline, paint);
        paint.setTextSize(originalSize);
    }

    private float dp(float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private float sp(float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }

    public static final class Slice {
        public final CharSequence label;
        public final long value;

        public Slice(CharSequence label, long value) {
            this.label = label;
            this.value = Math.max(0L, value);
        }
    }
}
