package com.qcamera.app

import android.app.Application
import android.content.Context
import com.qcamera.app.data.GroupRepository
import com.qcamera.app.data.SettingsStore
import com.qcamera.app.share.ShareHelper

class QCameraApplication : Application() {
    lateinit var settings: SettingsStore
        private set
    lateinit var groups: GroupRepository
        private set
    lateinit var shareHelper: ShareHelper
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        groups = GroupRepository(this, settings)
        shareHelper = ShareHelper(this, groups)
    }
}

val Context.app: QCameraApplication
    get() = applicationContext as QCameraApplication
