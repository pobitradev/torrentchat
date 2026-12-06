package com.bitchat.android.util

import com.bitchat.watch.BuildConfig

/**
 * Wear OS implementation of AppBuildInfo: same fully-qualified name as the
 * phone app's object in app/src/main, but this module's values. Shared
 * sources compiled into the watch app resolve AppBuildInfo to this object,
 * so applicationId-derived constants (e.g. AppConstants.UI's force-finish
 * action and permission) carry the watch app's own applicationId.
 */
object AppBuildInfo {
    val APPLICATION_ID: String = BuildConfig.APPLICATION_ID
}
