package com.elajazz.nightlisten

import android.app.Application
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class NightListenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.load(this)
        BookShelf.start(this)
        NaturalVoices.start(this)
        Speaker.start(this)
        Thumbnails.start(this)
        Playback.equalizer.value = Store.data.equalizer
        Playback.lamp.value = Store.data.lamp
        NewPipe.init(HttpDownloader(), Localization("en", "US"), ContentCountry("US"))
    }
}
