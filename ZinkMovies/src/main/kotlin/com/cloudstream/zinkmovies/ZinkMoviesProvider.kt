package com.cloudstream.zinkmovies

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.network.CloudflareKiller
import org.jsoup.nodes.Element

class ZinkMoviesProvider : MainAPI() {
    override var mainUrl = "https://new4.zinkmovies.casa"
    override var name = "ZinkMovies"
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override val lang = "ta"
    override val hasMainPage = true

    private val cfInterceptor by lazy { CloudflareKiller() }

    override val mainPage = mainPageOf(
        "$mainUrl/category/hollywood/" to "Hollywood",
        "$mainUrl/category/netflix/" to "Netflix",
        "$mainUrl/category/amzn-prime-video/" to "Amazon Prime",
        "$mainUrl/category/18/" to "Adult++"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page == 1) request.data else "${request.data}page/$page/"
        val doc = app.get(url, interceptor = cfInterceptor).document
        val homeList = doc.select("a[href*='zinkmovies.casa']").mapNotNull { element ->
            toSearchResult(element)
        }.distinctBy { it.url }

        return newHomePageResponse(request.name, homeList)
    }

    private fun toSearchResult(element: Element): SearchResponse? {
        val href = element.attr("href") ?: return null
        if (!href.contains("zinkmovies.casa") || href.endsWith("/") && href.count { it == '/' } <= 3) return null
        val titleElement = element.selectFirst(".poster-title, img") ?: return null
        val title = titleElement.attr("alt").ifEmpty { titleElement.text() }
        if (title.isBlank()) return null
        val posterUrl = fixUrlNull(element.selectFirst("img")?.attr("data-lazy-src") ?: element.selectFirst("img")?.attr("src"))

        return if (title.contains("Season", true) || title.contains("Series", true)) {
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
        val doc = app.get(searchUrl, interceptor = cfInterceptor).document
        return doc.select("a[href*='zinkmovies.casa']").mapNotNull { element ->
            toSearchResult(element)
        }.distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url, interceptor = cfInterceptor).document
        val title = doc.selectFirst("h1.hero-title, h1")?.text()?.trim() ?: "No Title"
        val poster = fixUrlNull(doc.selectFirst(".hero-image img, .poster-image img")?.attr("src"))
        val description = doc.selectFirst(".hero-description, .entry-content")?.text()?.trim()
        val isSeries = title.contains("Season", true) || title.contains("Series", true)

        return if (isSeries) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, listOf(newEpisode(url) { this.name = title })) {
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
        val doc = app.get(data, interceptor = cfInterceptor).document
        val links = doc.select("a[href*='hubcloud'], a[href*='drive'], a[href*='download']")
        for (link in links) {
            val href = link.attr("href") ?: continue
            loadExtractor(href, data, subtitleCallback, callback)
        }
        return true
    }
}