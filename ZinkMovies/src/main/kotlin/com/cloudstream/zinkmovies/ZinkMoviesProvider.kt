package com.cloudstream.zinkmovies

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.network.CloudflareKiller
import org.jsoup.nodes.Element

class ZinkMoviesProvider : MainAPI() {
    override var mainUrl = "https://new4.zinkmovies.casa"
    override var name = "ZinkMovies"
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override var lang = "ta"
    override val hasMainPage = true

    private val cfInterceptor by lazy { CloudflareKiller() }

    override val mainPage = mainPageOf(
        "$mainUrl/category/hollywood/" to "Hollywood",
        "$mainUrl/category/netflix/" to "Netflix",
        "$mainUrl/category/amzn-prime-video/" to "Amazon Prime",
        "$mainUrl/category/18/" to "Adult++"
    )

    override suspend fun getMainPage(page: Int, request: HomePageRequest): HomePageResponse {
        val document = app.get(request.data, interceptor = cfInterceptor).document
        val homeCards = document.select("div.movies-grid a, .poster-card").mapNotNull { element ->
            toSearchResult(element)
        }
        return newHomePageResponse(request.name, homeCards)
    }

    private fun toSearchResult(element: Element): SearchResponse? {
        val titleElem = element.selectFirst(".poster-title, img") ?: return null
        val title = titleElem.attr("alt").ifEmpty { titleElem.text() }
        val href = element.attr("href").ifEmpty { element.selectFirst("a")?.attr("href") } ?: return null
        val posterUrl = element.selectFirst("img")?.let { 
            it.attr("data-lazy-src").ifEmpty { it.attr("src") }
        }

        val isTvSeries = title.contains("Season", true) || title.contains("Series", true)
        
        return if (isTvSeries) {
            newTvSeriesSearchResponse(title, href, TvType.TvSeries) {
                this.posterUrl = posterUrl
            }
        } else {
            newMovieSearchResponse(title, href, TvType.Movie) {
                this.posterUrl = posterUrl
            }
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val searchUrl = "$mainUrl/?s=$query"
        val document = app.get(searchUrl, interceptor = cfInterceptor).document
        return document.select("div.movies-grid a, .poster-card, article a").mapNotNull { element ->
            toSearchResult(element)
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = app.get(url, interceptor = cfInterceptor).document
        val title = document.selectFirst("h1.hero-title, h1.entry-title, .title")?.text() ?: "No Title"
        val poster = document.selectFirst(".poster-image img, .entry-content img")?.let {
            it.attr("data-lazy-src").ifEmpty { it.attr("src") }
        }
        val description = document.selectFirst(".hero-description, .entry-content p")?.text()
        val isTvSeries = title.contains("Season", true) || title.contains("Series", true)

        return if (isTvSeries) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, emptyList()) {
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

    override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        val document = app.get(data, interceptor = cfInterceptor).document
        
        document.select("a.btn, a.download-link, .entry-content a").forEach { element ->
            val link = element.attr("href")
            val text = element.text()
            if (link.contains("hubcloud" ) || link.contains("drive") || link.contains("download")) {
                loadExtractor(link, element.text(), subtitleCallback, callback)
            }
        }
        
        return true
    }
}