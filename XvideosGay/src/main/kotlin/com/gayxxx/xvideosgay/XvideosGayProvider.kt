package com.gayxxx.xvideosgay

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URLEncoder

class XvideosGayProvider : MainAPI() {
    override var mainUrl = "https://www.xvideos.com"
    override var name = "XVideos Gay"
    override var lang = "en"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.NSFW)
    override val vpnStatus = VPNStatus.MightBeNeeded

    // Page index is appended as "/<n>" (0-based) by XVideos.
    override val mainPage = mainPageOf(
        "/gay" to "Newest",
        "/best-of-gay" to "Best",
        "/?k=amateur&typef=gay" to "Amateur",
    )

    private fun pagedUrl(path: String, page: Int): String {
        val p = page - 1
        return if (path.contains("?")) "$mainUrl$path&p=$p"
        else if (p == 0) "$mainUrl$path" else "$mainUrl$path/$p"
    }

    private fun Element.toResult(): SearchResponse? {
        val link: Element = selectFirst("p.title a, .thumb a") ?: return null
        val href = fixUrlNull(link.attr("href"))?.takeIf { it.contains("/video") } ?: return null
        val title = link.attr("title").ifBlank { link.text() }.trim().ifBlank { return null }
        val img: Element? = selectFirst("img")
        val poster = img?.attr("data-src")?.ifBlank { null } ?: img?.attr("src")
        return newMovieSearchResponse(title, href, TvType.NSFW) { posterUrl = poster }
    }

    private suspend fun list(url: String): List<SearchResponse> =
        app.get(url).document.select("div.thumb-block").mapNotNull { it.toResult() }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val items = list(pagedUrl(request.data, page))
        return newHomePageResponse(HomePageList(request.name, items, true), hasNext = items.isNotEmpty())
    }

    override suspend fun search(query: String): List<SearchResponse> =
        list("$mainUrl/?k=${URLEncoder.encode(query, "UTF-8")}&typef=gay")

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    private fun jsArg(page: String, fn: String): String? =
        Regex("""html5player\.$fn\(\s*['"](.+?)['"]\s*\)""").find(page)?.groupValues?.get(1)

    override suspend fun load(url: String): LoadResponse? {
        val res = app.get(url)
        val doc = res.document
        val page = res.text
        val title = jsArg(page, "setVideoTitle")
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?: return null
        return newMovieLoadResponse(title, url, TvType.NSFW, url) {
            posterUrl = jsArg(page, "setThumbUrl169")
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
            plot = doc.selectFirst("meta[name=description]")?.attr("content")
            tags = doc.select(".video-tags-list a.is-keyword").map { it.text() }
            duration = doc.selectFirst("meta[property=og:duration]")?.attr("content")
                ?.toIntOrNull()?.div(60)
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean {
        val page = app.get(data).text
        var found = false
        jsArg(page, "setVideoHLS")?.let { hls ->
            M3u8Helper.generateM3u8(name, hls, "$mainUrl/").forEach(callback)
            found = true
        }
        listOf("setVideoUrlHigh" to Qualities.P480.value, "setVideoUrlLow" to Qualities.P240.value)
            .forEach { (fn, q) ->
                val mp4 = jsArg(page, fn) ?: return@forEach
                callback(newExtractorLink(name, "$name MP4", mp4, ExtractorLinkType.VIDEO) {
                    referer = "$mainUrl/"
                    quality = q
                })
                found = true
            }
        return found
    }
}
