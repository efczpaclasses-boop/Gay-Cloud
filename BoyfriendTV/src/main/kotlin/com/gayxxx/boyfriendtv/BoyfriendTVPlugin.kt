package com.gayxxx.boyfriendtv

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class BoyfriendTVPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(BoyfriendTVProvider())
    }
}
