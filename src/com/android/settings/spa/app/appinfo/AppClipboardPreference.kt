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

package com.android.settings.spa.app.appinfo

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.database.ContentObserver
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settings.R
import com.android.settingslib.spa.widget.preference.Preference
import com.android.settingslib.spa.widget.preference.PreferenceModel
import com.android.settingslib.spaprivileged.model.app.hasFlag
import com.android.settingslib.spaprivileged.model.app.userId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.avium.app.ClipboardAccessManager
import org.avium.provider.SettingsExt

private const val TAG = "AppClipboardPreference"
private const val PERMISSION_PACKAGE = "org.avium.permission"
private const val CLIPBOARD_READ_ACTIVITY =
    "org.avium.permission.ui.clipboard.AppClipboardReadPermissionAlias"
private const val CLIPBOARD_WRITE_ACTIVITY =
    "org.avium.permission.ui.clipboard.AppClipboardWritePermissionAlias"

@Composable
fun AppClipboardPreference(app: ApplicationInfo) {
    AppClipboardOpPreference(
        app = app,
        op = ClipboardAccessManager.OP_READ,
        titleRes = R.string.avium_clipboard_read_title,
    )
    AppClipboardOpPreference(
        app = app,
        op = ClipboardAccessManager.OP_WRITE,
        titleRes = R.string.avium_clipboard_write_title,
    )
}

@Composable
private fun AppClipboardOpPreference(
    app: ApplicationInfo,
    op: Int,
    titleRes: Int,
) {
    val context = LocalContext.current
    val presenter = remember(app, op) { AppClipboardPresenter(context, app, op) }
    val available by presenter.isAvailableFlow.collectAsStateWithLifecycle(initialValue = false)
    if (!available) return

    val summary by presenter.summaryFlow.collectAsStateWithLifecycle(
        initialValue = stringResource(R.string.summary_placeholder),
    )
    Preference(
        object : PreferenceModel {
            override val title = stringResource(titleRes)
            override val summary = { summary }
            override val enabled = { presenter.isEnabled() }
            override val onClick = presenter::startActivity
        }
    )
}

private class AppClipboardPresenter(
    private val context: Context,
    private val app: ApplicationInfo,
    private val op: Int,
) {
    private val manager: ClipboardAccessManager? =
        context.getSystemService(ClipboardAccessManager::class.java)

    val isAvailableFlow = flow { emit(isAvailable()) }.flowOn(Dispatchers.IO)

    val summaryFlow = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        val resolver = context.contentResolver
        try {
            resolver.registerContentObserver(
                Settings.Secure.getUriFor(SettingsExt.Secure.AVIUM_CLIPBOARD_RULES),
                false,
                observer,
                app.userId,
            )
            resolver.registerContentObserver(
                Settings.Secure.getUriFor(SettingsExt.Secure.AVIUM_CLIPBOARD_MANAGED_SYSTEM_APPS),
                false,
                observer,
                app.userId,
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to observe clipboard settings for user ${app.userId}", e)
        }
        trySend(Unit)
        awaitClose {
            resolver.unregisterContentObserver(observer)
        }
    }.conflate().map { getSummary() }.flowOn(Dispatchers.IO)

    fun isEnabled(): Boolean = app.hasFlag(ApplicationInfo.FLAG_INSTALLED) && app.enabled

    private fun resolveLaunchUserId(intent: Intent): Int {
        val pm = context.packageManager
        if (pm.resolveActivityAsUser(intent, 0, app.userId) != null) {
            return app.userId
        }
        val myUserId = UserHandle.myUserId()
        if (myUserId != app.userId && pm.resolveActivityAsUser(intent, 0, myUserId) != null) {
            return myUserId
        }
        return UserHandle.USER_NULL
    }

    private fun isAvailable(): Boolean {
        if (app.isInstantApp) return false
        val mgr = manager ?: return false
        if (resolveLaunchUserId(buildLaunchIntent()) == UserHandle.USER_NULL) {
            return false
        }
        return try {
            !mgr.isCoreExemptPackage(app.packageName, app.userId)
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun getSummary(): String {
        val mgr = manager ?: return ""
        val userId = app.userId
        val isSys = (app.flags and
            (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
        return try {
            if (isSys && !mgr.isSystemAppManaged(app.packageName, userId)) {
                context.getString(R.string.avium_clipboard_access_system_default)
            } else {
                policyLabel(mgr.getPolicy(app.packageName, op, userId))
            }
        } catch (_: RuntimeException) {
            ""
        }
    }

    private fun policyLabel(mode: Int): String = context.getString(
        when (mode) {
            ClipboardAccessManager.MODE_ALLOW_ALWAYS -> R.string.avium_clipboard_policy_allow_always
            ClipboardAccessManager.MODE_ALLOW_FOREGROUND ->
                R.string.avium_clipboard_policy_allow_foreground
            ClipboardAccessManager.MODE_ALLOW_TEMPORARY ->
                R.string.avium_clipboard_policy_allow_temporary
            ClipboardAccessManager.MODE_DENY_ALWAYS -> R.string.avium_clipboard_policy_deny_always
            else -> R.string.avium_clipboard_policy_ask
        }
    )

    private fun buildLaunchIntent(): Intent = Intent().apply {
        val activityClass = if (op == ClipboardAccessManager.OP_WRITE) {
            CLIPBOARD_WRITE_ACTIVITY
        } else {
            CLIPBOARD_READ_ACTIVITY
        }
        component = ComponentName(PERMISSION_PACKAGE, activityClass)
        putExtra(ClipboardAccessManager.EXTRA_PACKAGE_NAME, app.packageName)
        putExtra(ClipboardAccessManager.EXTRA_USER_ID, app.userId)
        putExtra(ClipboardAccessManager.EXTRA_OP, op)
    }

    fun startActivity() {
        try {
            val intent = buildLaunchIntent()
            val launchUserId = resolveLaunchUserId(intent)
            if (launchUserId == UserHandle.USER_NULL) return
            context.startActivityAsUser(intent, UserHandle.of(launchUserId))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Unable to open clipboard management for ${app.packageName}", e)
        }
    }
}
