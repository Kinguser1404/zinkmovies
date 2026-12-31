package com.cloudstream.zinkmovies
import com.lagradost.cloudstream3.MainPageRequest

import com.cloudstream.cloudstream3.*
import com.cloudstream.cloudstream3.utils.*
import com.cloudstream.cloudstream3.network.CloudflareKiller
import org.jsoup.nodes.Element

class ZinkMoviesProvider : MainAPI() {
    override var mainUrl = "https://new4.zinkmovies.casa"
    override var name = "ZinkMovies"
    override var lang = "ta"
    override val hasMainPage = true
    override val supportedTypes = setOf(
        TvType.Movie,
        TvType.TvSeries
    )

    private val cfInterceptor by lazy { CloudflareKiller() }

    override val mainPage = mainPageOf(
        "$mainUrl/category/hollywood/" to "Hollywood",
        "$mainUrl/category/netflix/" to "Netflix",
        "$mainUrl/category/amzn-prime-video/" to "Amazon Prime",
        "$mainUrl/category/18/" to "Adult++"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? {
        val url = if (page == 1) {
            request.data
        } else {
            "${request.data}page/$page/"
        }

        val doc = app.get(url, interceptor = cfInterceptor).document
        val items = doc.select("div.movies-grid a, div.poster-card").mapNotNull { it.toSearchResult() }

        return newHomePageResponse(request.name, items)
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val titleElement = this.selectFirst("p.poster-title, img") ?: return null
        val title = titleElement.attr("alt").ifEmpty { titleElement.text() }
        val href = fixUrlNull(this.attr("href").ifEmpty { this.selectFirst("a")?.attr("href") ?: return null })
        val posterUrl = fixUrlNull(this.selectFirst("img")?.attr("data-lazy-src") ?: this.selectFirst("img")?.attr("src"))

        return newMovieSearchResponse(title, href, TvType.Movie) {
            this.posterUrl = posterUrl
        }
    }

    override suspend fun search(query: String): List<SearchResponse>? {
        val url = "$mainUrl/?s=$query"
        val doc = app.get(url, interceptor = cfInterceptor).document
        return doc.select("div.movies-grid a, div.poster-card").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url, interceptor = cfInterceptor).document

        val title = doc.selectFirst("h1.hero-title, h1")?.text()?.trim() ?: "No Title"
        val poster = fixUrlNull(doc.selectFirst("div.hero-image img, .poster-image img")?.attr("src"))
        val description = doc.selectFirst("div.hero-description, .entry-content")?.text()?.trim()
        val tvType = if (title.contains("Series", true) || title.contains("Season", true)) TvType.TvSeries else TvType.Movie

        val episodes = listOf(
            newEpisode(url) {
                this.name = "Full Movie / Episode"
                this.season = 1
                this.episode = 1
            }
        )

        return if (tvType == TvType.TvSeries) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
                this.posterUrl = poster
                this.plot = description
            }
        } else {
            newMovieLoadResponse(title, url, TvType.Movie, url) {
                this.posterUrl = poster
                this.plot = description
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val doc = app.get(data, interceptor = cfInterceptor).document

        doc.select("a[href*='hubcloud'], a[href*='drive'], a.btn, a[href*='watch']").forEach { element ->
            val link = element.attr("href")
            if (link.isNotBlank()) {
                loadExtractor(link, data, subtitleCallback, callback)
            }
        }

        return true
    }
}