package com.cloudstream.zinkmovies

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.network.CloudflareKiller
import org.jsoup.nodes.Element

class ZinkMoviesProvider : MainAPI() {
    override var mainUrl = "https://new4.zinkmovies.casa"
    override var name = "ZinkMovies"
    override var lang = "en"
    override val hasMainPage = true
    override val supportedTypes = setOf(
        TvType.Movie,
        TvType.TvSeries
    )

    private val cfInterceptor by lazy { CloudflareKiller() }

    override val mainPage = mainPageOf(
        "$mainUrl/category/hollywood/" to "Hollywood",
        "$mainUrl/category/netflix/" to "Netflix",
        "$mainUrl/category/amzn-prime-video/" to "Amazon Prime"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? {
        val url = if (page == 1) request.data else "${request.data}page/$page/"
        val doc = app.get(url, interceptor = cfInterceptor).document
        val home = doc.select("a[href*='${mainUrl.replace("https://", "")}']").mapNotNull { it.toSearchResult() }
        return newHomePageResponse(request.name, home)
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val href = fixUrlNull(this.attr("href")) ?: return null
        if (!href.contains(mainUrl)) return null
        val titleElem = this.selectFirst(".poster-title") ?: this.selectFirst("img") ?: return null
        val title = titleElem.attr("alt").ifEmpty { titleElem.text() }
        if (title.isEmpty()) return null
        val posterUrl = fixUrlNull(this.selectFirst("img")?.attr("data-lazy-src") ?: this.selectFirst("img")?.attr("src"))

        return if (title.contains("Series", true) || title.contains("Season", true)) {
            newTvSeriesSearchResponse(title, href, TvType.TvSeries) {
                this.posterUrl = posterUrl
            }
        } else {
            newMovieSearchResponse(title, href, TvType.Movie) {
                this.posterUrl = posterUrl
            }
        }
    }

    override suspend fun search(query: String): List<SearchResponse>? {
        val url = "$mainUrl/?s=$query"
        val doc = app.get(url, interceptor = cfInterceptor).document
        return doc.select("a[href*='${mainUrl.replace("https://", "")}']").mapNotNull { it.toSearchResult() }.distinctBy { it.url }
    }

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url, interceptor = cfInterceptor).document
        val title = doc.selectFirst("h1, .entry-title, .hero-title")?.text()?.trim() ?: "No Title"
        val poster = fixUrlNull(doc.selectFirst("img[data-lazy-src], img.attachment-post-thumbnail")?.attr("data-lazy-src") ?: doc.selectFirst("img")?.attr("src"))
        val description = doc.selectFirst(".entry-content, .hero-description")?.text()?.trim()
        val isSeries = title.contains("Season", true) || title.contains("Series", true)

        val episodes = mutableListOf<Episode>()
        doc.select("a[href*='hubcloud'], a[href*='drive'], a.btn, .download-links a").forEachIndexed { index, element ->
            val link = element.attr("href")
            val epName = element.text().ifEmpty { "Link ${index + 1}" }
            if (link.isNotEmpty()) {
                episodes.add(
                    newEpisode(link) {
                        this.name = epName
                        this.episode = index + 1
                    }
                )
            }
        }

        return if (isSeries) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
                this.posterUrl = poster
                this.plot = description
            }
        } else {
            newMovieLoadResponse(title, url, TvType.Movie, episodes) {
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
        loadExtractor(data, data, subtitleCallback, callback)
        return true
    }
}