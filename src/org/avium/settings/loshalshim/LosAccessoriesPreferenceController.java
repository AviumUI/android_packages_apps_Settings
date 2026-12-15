/*
 * Copyright (C) 2026 The AviumUI Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.avium.settings.loshalshim;

import android.content.Context;

import com.android.settings.core.BasePreferenceController;

import org.avium.loshalshim.accessories.AccessoriesInterface;

public class LosAccessoriesPreferenceController extends BasePreferenceController {
    public LosAccessoriesPreferenceController(Context context, String key) {
        super(context, key);
    }

    @Override
    public int getAvailabilityStatus() {
        try {
            AccessoriesInterface ai = AccessoriesInterface.getInstance(mContext);
            if (ai != null && ai.checkService()) {
                return AVAILABLE;
            }
        } catch (Throwable ignored) {
        }
        return UNSUPPORTED_ON_DEVICE;
    }
}
