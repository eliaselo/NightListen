package com.elajazz.nightlisten

import android.app.Application
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class NightListenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NewPipe.init(HttpDownloader(), Localization("en", "US"), ContentCountry("US"))
    }
}
