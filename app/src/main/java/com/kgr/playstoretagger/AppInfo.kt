package com.kgr.playstoretagger

import android.graphics.drawable.Drawable

data class AppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    val installerPackage: String?,
    val installerLabel: String,
    val isSystemApp: Boolean
)

enum class FilterMode { NON_PLAY, ALL, SYSTEM }
enum class TagMode { TAG, UNTAG }
