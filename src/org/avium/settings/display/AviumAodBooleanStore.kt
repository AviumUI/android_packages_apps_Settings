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
package org.avium.settings.display

import android.content.Context
import com.android.settingslib.datastore.AbstractKeyedDataObservable
import com.android.settingslib.datastore.DataChangeReason
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyedObserver
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.datastore.SettingsStore

@Suppress("UNCHECKED_CAST")
class AviumAodBooleanStore(
    context: Context,
    private val settingsKey: String,
    private val default: Boolean = false,
    private val settingsStore: SettingsStore = SettingsSecureStore.get(context),
) : AbstractKeyedDataObservable<String>(), KeyedObserver<String>, KeyValueStore {

    override fun contains(key: String) = settingsStore.contains(settingsKey)

    override fun <T : Any> getDefaultValue(key: String, valueType: Class<T>) = default as T

    override fun <T : Any> getValue(key: String, valueType: Class<T>): T? =
        settingsStore.getValue(settingsKey, valueType) ?: getDefaultValue(key, valueType)

    override fun <T : Any> setValue(key: String, valueType: Class<T>, value: T?) {
        settingsStore.setValue(settingsKey, valueType, value)
        notifyChange(key, if (value == null) DataChangeReason.DELETE else DataChangeReason.UPDATE)
    }

    override fun onFirstObserverAdded() {
        settingsStore.addObserver(settingsKey, this, HandlerExecutor.main)
    }

    override fun onLastObserverRemoved() {
        settingsStore.removeObserver(settingsKey, this)
    }

    override fun onKeyChanged(key: String, reason: Int) {
        notifyChange(reason)
    }
}
