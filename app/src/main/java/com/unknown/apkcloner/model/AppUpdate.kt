package com.unknown.apkcloner.model

data class AppUpdate(
    val versionCode: Long,
    val versionName: String,
    val downloadUrl: String,
    val sha256: String,
    val releaseNotes: String
)
