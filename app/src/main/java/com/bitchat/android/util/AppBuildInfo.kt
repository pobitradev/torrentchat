package com.bitchat.android.util

import com.bitchat.android.BuildConfig

/**
 * This module's build identity, exposed under a module-neutral name.
 *
 * Sources shared with the Wear OS app (see the include list in
 * wear/build.gradle.kts) are compiled into both modules, but each module
 * generates its BuildConfig under its own namespace, so shared code cannot
 * import one module's BuildConfig directly. Shared code reads build identity
 * through this object instead; the wear module ships its own implementation
 * with the same fully-qualified name in wear/src/main.
 */
object AppBuildInfo {
    val APPLICATION_ID: String = BuildConfig.APPLICATION_ID
}
