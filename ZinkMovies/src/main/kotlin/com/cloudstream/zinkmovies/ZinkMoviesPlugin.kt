package com.cloudstream.zinkmovies

import com.cloudstream.cloudstream3.plugins.CloudstreamPlugin
import com.cloudstream.cloudstream3.plugins.Plugin
import android.content.Context

@CloudstreamPlugin
class ZinkMoviesPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(ZinkMoviesProvider())
    }
}