package com.example.trackerano.data

import android.content.Context

fun Context.trackingRepository(): TrackingRepository =
    TrackingRepository(AppDatabase.getDatabase(applicationContext).trackingDao())
