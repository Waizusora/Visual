package com.waizusora.visual.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * Android platform boundary for the app's All Files Access permission.
 *
 * The app targets Android 11 (API 30) and newer. No legacy storage-permission
 * fallback is provided here.
 */
internal object AllFilesAccessManager {

    fun state(): StorageAccessPolicy.State =
        StorageAccessPolicy.evaluate(
            apiLevel = Build.VERSION.SDK_INT,
            hasAllFilesAccess = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                Environment.isExternalStorageManager(),
        )

    fun hasAccess(): Boolean = state() == StorageAccessPolicy.State.GRANTED

    fun createAppSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    fun createGeneralSettingsIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
}
