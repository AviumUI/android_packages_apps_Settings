/*
 * Copyright (C) 2022 The Android Open Source Project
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

package com.android.settings.biometrics.fingerprint;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.fingerprint.FingerprintSensorProperties;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.RotationUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Surface;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.settings.R;
import com.android.systemui.biometrics.shared.model.UdfpsOverlayParams;

/**
 * View corresponding with udfps_enroll_view.xml
 */
public class UdfpsEnrollView extends FrameLayout implements UdfpsEnrollHelper.Listener {
    private static final String TAG = "UdfpsEnrollView";
    @NonNull
    private final UdfpsEnrollDrawable mFingerprintDrawable;
    @NonNull
    private final UdfpsEnrollProgressBarDrawable mFingerprintProgressDrawable;
    @NonNull
    private final Handler mHandler;

    @NonNull
    private ImageView mFingerprintProgressView;

    private static final float MIN_PROGRESS_BAR_PADDING_DP = 24f;
    private static final float EDGE_CLEARANCE_DP = 8f;

    private int mBaseProgressBarRadius;
    private int mMaxExternalProgressBarRadius = Integer.MAX_VALUE;
    private int mProgressBarRadius;

    // sensorRect may be bigger than the sensor. True sensor dimensions are defined in
    // overlayParams.sensorBounds
    private Rect mSensorRect;
    private UdfpsOverlayParams mOverlayParams;

    public UdfpsEnrollView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mFingerprintDrawable = new UdfpsEnrollDrawable(mContext, attrs);
        mFingerprintProgressDrawable = new UdfpsEnrollProgressBarDrawable(context, attrs);
        mHandler = new Handler(Looper.getMainLooper());
    }

    @Override
    protected void onFinishInflate() {
        ImageView fingerprintView = findViewById(R.id.udfps_enroll_animation_fp_view);
        fingerprintView.setImageDrawable(mFingerprintDrawable);
        mFingerprintProgressView = findViewById(R.id.udfps_enroll_animation_fp_progress_view);
        mFingerprintProgressView.setImageDrawable(mFingerprintProgressDrawable);
    }

    // Implements UdfpsEnrollHelper.Listener
    @Override
    public void onEnrollmentProgress(int remaining, int totalSteps) {
        mHandler.post(() -> {
            mFingerprintProgressDrawable.onEnrollmentProgress(remaining, totalSteps);
            mFingerprintDrawable.onEnrollmentProgress(remaining, totalSteps);
        });
    }

    @Override
    public void onEnrollmentHelp(int remaining, int totalSteps) {
        mHandler.post(() -> mFingerprintProgressDrawable.onEnrollmentHelp(remaining, totalSteps));
    }

    @Override
    public void onAcquired(boolean animateIfLastStepGood) {
        mHandler.post(() -> {
            onFingerUp();
            if (animateIfLastStepGood) mFingerprintProgressDrawable.onLastStepAcquired();
        });
    }

    @Override
    public void onPointerDown(int sensorId) {
        onFingerDown();
    }

    @Override
    public void onPointerUp(int sensorId) {
        onFingerUp();
    }

    public UdfpsOverlayParams getOverlayParams() {
        return mOverlayParams;
    }

    /**
     * Set UdfpsOverlayParams
     */
    public void setOverlayParams(UdfpsOverlayParams params) {
        mOverlayParams = params;

        post(() -> {
            mBaseProgressBarRadius =
                    (int) (mOverlayParams.getScaleFactor() * getContext().getResources().getInteger(
                            R.integer.config_udfpsEnrollProgressBar));
            mSensorRect = new Rect(mOverlayParams.getSensorBounds());
            mProgressBarRadius = computeEffectiveProgressBarRadius(
                    mBaseProgressBarRadius, getRotatedSensorBounds());

            onSensorRectUpdated();
        });
    }

    /**
     * Set UdfpsEnrollHelper
     */
    public void setEnrollHelper(UdfpsEnrollHelper enrollHelper) {
        mFingerprintDrawable.setEnrollHelper(enrollHelper);
        enrollHelper.setListener(this);
    }

    /**
     * Adjust progress bar radius only for decreasing.
     * @param decreasePadding the decrease padding
     */
    void setDecreasePadding(int decreasePadding) {
        mProgressBarRadius = Math.max(0, mProgressBarRadius - decreasePadding);
        if (mOverlayParams != null && mSensorRect != null) {
            onSensorRectUpdated();
        }
    }

    /**
     * Caps the progress bar radius so the ring clears neighboring UI such as the footer button.
     */
    void setMaxProgressBarRadius(int maxRadius) {
        mMaxExternalProgressBarRadius = Math.max(0, maxRadius);
        if (mOverlayParams == null || mSensorRect == null) {
            return;
        }
        final int updatedRadius = computeEffectiveProgressBarRadius(
                mBaseProgressBarRadius, getRotatedSensorBounds());
        if (updatedRadius != mProgressBarRadius) {
            mProgressBarRadius = updatedRadius;
            onSensorRectUpdated();
        }
    }

    /**
     * Re-applies layout margins if the parent container moved on screen (e.g. after system bar
     * inset changes).
     */
    void updateOverlayDimensions() {
        if (mOverlayParams == null || mSensorRect == null) {
            return;
        }
        updateDimensions();
    }

    @Nullable
    Rect getRotatedSensorBounds() {
        if (mOverlayParams == null) {
            return null;
        }
        // Original sensorBounds assume portrait mode.
        final Rect rotatedBounds = new Rect(mOverlayParams.getSensorBounds());
        final int rotation = mOverlayParams.getRotation();
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            RotationUtils.rotateBounds(
                    rotatedBounds,
                    mOverlayParams.getNaturalDisplayWidth(),
                    mOverlayParams.getNaturalDisplayHeight(),
                    rotation
            );
        }
        return rotatedBounds;
    }

    int getProgressRingTopOnScreen() {
        if (mOverlayParams == null || mSensorRect == null) {
            return -1;
        }
        final Rect rotatedBounds = getRotatedSensorBounds();
        if (rotatedBounds == null) {
            return -1;
        }
        return rotatedBounds.top - mProgressBarRadius;
    }

    private int computeEffectiveProgressBarRadius(int desiredRadius, @Nullable Rect rotatedBounds) {
        int clamped = Math.min(desiredRadius, mMaxExternalProgressBarRadius);
        if (mOverlayParams == null || rotatedBounds == null) {
            return Math.max(0, clamped);
        }
        final int rotation = mOverlayParams.getRotation();
        final boolean isLandscape =
                rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270;
        final int displayWidth = isLandscape
                ? mOverlayParams.getNaturalDisplayHeight()
                : mOverlayParams.getNaturalDisplayWidth();
        final int displayHeight = isLandscape
                ? mOverlayParams.getNaturalDisplayWidth()
                : mOverlayParams.getNaturalDisplayHeight();

        if (displayWidth > 0 && displayHeight > 0
                && rotatedBounds.left >= 0 && rotatedBounds.top >= 0
                && rotatedBounds.right <= displayWidth
                && rotatedBounds.bottom <= displayHeight) {
            final int edgeMarginPx = (int) TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, EDGE_CLEARANCE_DP,
                    getResources().getDisplayMetrics());
            final int minPaddingPx = (int) TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, MIN_PROGRESS_BAR_PADDING_DP,
                    getResources().getDisplayMetrics());
            final int maxEdgePadding = Math.min(
                    Math.min(rotatedBounds.left, displayWidth - rotatedBounds.right),
                    Math.min(rotatedBounds.top, displayHeight - rotatedBounds.bottom)
            ) - edgeMarginPx;
            final int floor = Math.min(desiredRadius, minPaddingPx);
            clamped = Math.min(clamped, Math.max(floor, maxEdgePadding));
        }
        return Math.max(0, clamped);
    }

    private void onSensorRectUpdated() {
        updateDimensions();

        // Updates sensor rect in relation to the overlay view
        mSensorRect.set(getPaddingX(), getPaddingY(),
                (mOverlayParams.getSensorBounds().width() + getPaddingX()),
                (mOverlayParams.getSensorBounds().height() + getPaddingY()));
        mFingerprintDrawable.onSensorRectUpdated(new RectF(mSensorRect));
    }

    private void updateDimensions() {
        final Rect rotatedBounds = getRotatedSensorBounds();
        if (rotatedBounds == null) {
            return;
        }
        final int rotation = mOverlayParams.getRotation();

        // Use parent view's and rotatedBound's absolute coordinates to decide the margins of
        // UdfpsEnrollView, so that its center keeps consistent with sensor rect's.
        ViewGroup parentView = (ViewGroup) getParent();
        if (parentView == null) {
            return;
        }
        MarginLayoutParams marginLayoutParams = (MarginLayoutParams) getLayoutParams();
        FrameLayout.LayoutParams params = (LayoutParams) getLayoutParams();
        final int targetHeight = rotatedBounds.height() + 2 * getPaddingX();
        final int targetWidth = rotatedBounds.width() + 2 * getPaddingY();
        if (rotation == Surface.ROTATION_0 || rotation == Surface.ROTATION_180) {
            final int[] coords = parentView.getLocationOnScreen();
            final int parentLeft = coords[0];
            final int parentTop = coords[1];
            final int parentRight = parentLeft + parentView.getWidth();
            params.gravity = Gravity.RIGHT | Gravity.TOP;
            final int rightMargin = parentRight - rotatedBounds.right - getPaddingX();
            final int topMargin = rotatedBounds.top - parentTop - getPaddingY();
            if (marginLayoutParams.rightMargin == rightMargin
                    && marginLayoutParams.topMargin == topMargin
                    && params.height == targetHeight
                    && params.width == targetWidth) {
                return;
            }
            marginLayoutParams.rightMargin = rightMargin;
            marginLayoutParams.topMargin = topMargin;
        } else {
            final int[] coords = parentView.getLocationOnScreen();
            final int parentLeft = coords[0];
            final int parentTop = coords[1];
            final int parentRight = parentLeft + parentView.getWidth();
            final int parentBottom = parentTop + parentView.getHeight();
            if (rotation == Surface.ROTATION_90) {
                params.gravity = Gravity.RIGHT | Gravity.BOTTOM;
                final int rightMargin = parentRight - rotatedBounds.right - getPaddingX();
                final int bottomMargin = parentBottom - rotatedBounds.bottom - getPaddingY();
                if (marginLayoutParams.rightMargin == rightMargin
                        && marginLayoutParams.bottomMargin == bottomMargin
                        && params.height == targetHeight
                        && params.width == targetWidth) {
                    return;
                }
                marginLayoutParams.rightMargin = rightMargin;
                marginLayoutParams.bottomMargin = bottomMargin;
            } else if (rotation == Surface.ROTATION_270) {
                params.gravity = Gravity.LEFT | Gravity.BOTTOM;
                final int leftMargin = rotatedBounds.left - parentLeft - getPaddingX();
                final int bottomMargin = parentBottom - rotatedBounds.bottom - getPaddingY();
                if (marginLayoutParams.leftMargin == leftMargin
                        && marginLayoutParams.bottomMargin == bottomMargin
                        && params.height == targetHeight
                        && params.width == targetWidth) {
                    return;
                }
                marginLayoutParams.leftMargin = leftMargin;
                marginLayoutParams.bottomMargin = bottomMargin;
            }
        }

        params.height = targetHeight;
        params.width = targetWidth;
        setLayoutParams(params);
    }

    private void onFingerDown() {
        if (mOverlayParams.getSensorType() == FingerprintSensorProperties.TYPE_UDFPS_OPTICAL) {
            mFingerprintDrawable.setShouldSkipDraw(true);
        }
        mFingerprintDrawable.invalidateSelf();
    }

    private void onFingerUp() {
        mFingerprintDrawable.setShouldSkipDraw(false);
        mFingerprintDrawable.invalidateSelf();
    }

    private int getPaddingX() {
        return mProgressBarRadius;
    }

    private int getPaddingY() {
        return mProgressBarRadius;
    }
}
