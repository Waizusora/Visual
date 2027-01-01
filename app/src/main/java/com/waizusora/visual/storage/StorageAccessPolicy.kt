package com.waizusora.visual.storage

/**
 * Evaluates whether the app can use its selected shared-storage access model.
 *
 * All Files Access is available from Android 11 (API 30). This policy deliberately
 * does not fall back to legacy storage permissions on older Android versions.
 */
internal object StorageAccessPolicy {

    enum class State {
        GRANTED,
        REQUEST_REQUIRED,
        UNSUPPORTED_API,
    }

    fun evaluate(
        apiLevel: Int,
        hasAllFilesAccess: Boolean,
    ): State {
        require(apiLevel > 0) { "API level must be positive" }

        return when {
            apiLevel < ANDROID_11_API -> State.UNSUPPORTED_API
            hasAllFilesAccess -> State.GRANTED
            else -> State.REQUEST_REQUIRED
        }
    }

    private const val ANDROID_11_API = 30
}
