package com.cloudstream.zinkmovies

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.network.CloudflareKiller
import org.jsoup.nodes.Element

class ZinkMoviesProvider : MainAPI() {
    override var mainUrl = "https://new4.zinkmovies.casa"
    override var name = "ZinkMovies"
    override var supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override var lang = "ta"
    override bool hasMainPage = true

    private val cfInterceptor by lazy { CloudflareKiller() }

    override val mainPage = mainPageOf(
        "$mainUrl/category/hollywood/" to "Hollywood",
        "$mainUrl/category/netflix/" to "Netflix",
        "$mainUrl/category/amzn-prime-video/" to "Amazon Prime",
        "$mainUrl/category/18/" to "Adult++"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page == 1) request.data else "${request.data}page/$page/"
        val document = app.get(url, interceptor = cfInterceptor).document
        val home = document.select("div.movies-grid a, .poster-card, article").mapNotNull { it.toSearchResult() }
        return newHomePageResponse(request.name, home)
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val titleStr = this.attr("title").ifEmpty { this.selectFirst(".poster-title, h2, h3")?.text() } ?: return null
        val href = fixUrl(this.attr("href"))
        val posterUrl = fixUrl(this.selectFirst("img")?.attr("data-lazy-src") ?: this.selectFirst("img")?.attr("src"))
        val isTv = titleStr.contains("Series" , ignoreCase = true) || titleStr.contains("Season" , ignoreCase = true)

        return if (isTv) {
            newTvSeriesSearchResponse(titleStr, href, TvType.TvSeries) {
                this.posterUrl = posterUrl
            }
        } else {
            newMovieSearchResponse(titleStr, href, TvType.Movie) {
                this.posterUrl = posterUrl
            }
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val searchUrl = "$mainUrl/?s=$query"
        val document = app.get(searchUrl, interceptor = cfInterceptor).document
        return document.select("div.movies-grid a, .poster-card, article").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url, interceptor = cfInterceptor).document
        val title = document.selectFirst("h1.entry-title, h1, .hero-title")?.text()?.trim() ?: "No Title"
        val poster = fixUrl(document.selectFirst("div.poster-image img, .entry-content img, .hero-image img")?.attr("src"))
        val description = document.selectFirst(".entry-content, .hero-description")?.text()?.trim()
        val isTv = title.contains("Series", ignoreCase = true) || title.contains("Season", ignoreCase = true)

        val episodes = mutableListOf<Episode>()
        document.select("a.btn, a[href*="hubcloud"], a[href*="gdrive"], a[href*="drive"]").forEach { link ->
            val href = link.attr("href")
            val name = link.text()
            if (href.isNotEmpty()) {
                episodes.add(Episode(data = href, name = name))
            }
        }

        return if (isTv) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
                this.posterUrl = poster
                this.plot = description
            }
        } else {
            newMovieLoadResponse(title, url, TvType.Movie, episodes.firstOrNull()?.data ?: url) {
                this.posterUrl = poster
                this.plot = description
            }
        }
    }

    override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        loadExtractor(data, data, subtitleCallback, callback)
        return true
    }
}