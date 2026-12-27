package io.github.andreiculeva.dropframe

import android.app.Application
import io.github.andreiculeva.dropframe.media.Past

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Past.begin(this)
    }
}
