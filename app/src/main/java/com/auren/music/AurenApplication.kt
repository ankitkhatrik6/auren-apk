package com.auren.music

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.auren.music.di.AurenAppContainer

class AurenApplication : Application(), ImageLoaderFactory {
    lateinit var container: AurenAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AurenAppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = container.imageLoader
}
