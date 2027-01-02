package com.sensescan.ui

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle

/**
 * Call it before `super.onCreate`. The framework saves its own "a request is open" flag after `onSaveInstanceState`
 * and restores it before `onCreate`. Restored, it answers the next request "denied" at once with no dialog and never
 * clears it, which would send someone who never refused to the system settings. [PackageTextActivity] tracks its open
 * request itself, so the flag is removed once the framework has stored it. The post-save callback exists from
 * Android 10; before that the old behavior stays.
 */
internal fun Activity.dropFrameworkPermissionFlagFromSavedState() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
        override fun onActivityPostSaveInstanceState(activity: Activity, outState: Bundle) {
            outState.remove("android:hasCurrentPermissionsRequest")
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

        override fun onActivityStarted(activity: Activity) = Unit

        override fun onActivityResumed(activity: Activity) = Unit

        override fun onActivityPaused(activity: Activity) = Unit

        override fun onActivityStopped(activity: Activity) = Unit

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

        override fun onActivityDestroyed(activity: Activity) = Unit
    })
}
