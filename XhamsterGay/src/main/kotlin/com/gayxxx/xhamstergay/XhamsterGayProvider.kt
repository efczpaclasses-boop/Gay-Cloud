package com.gayxxx.xhamstergay

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URLEncoder

class XhamsterGayProvider : MainAPI() {
    override var mainUrl = "https://xhamster.com"
    override var name = "xHamster Gay"
    override var lang = "en"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.NSFW)
    override val vpnStatus = VPNStatus.MightBeNeeded

    override val mainPage = mainPageOf(
        "/gay/newest" to "Newest",
        "/gay/best/weekly" to "Best This Week",
        "/gay/best/monthly" to "Best This Month",
        "/gay/categories/amateur" to "Amateur",
    )

    private fun Element.toResult(): SearchResponse? {
        val link: Element = selectFirst("a.video-thumb-info__name, a[data-role=thumb-link]")
            ?: selectFirst("a[href*=/videos/]") ?: return null
        val href = fixUrlNull(link.attr("href"))?.takeIf { it.contains("/videos/") } ?: return null
        val img: Element? = selectFirst("img")
        val title = link.attr("title").ifBlank { link.text() }.trim()
            .ifBlank { img?.attr("alt")?.trim().orEmpty() }
            .ifBlank { return null }
        val poster = img?.attr("src")?.ifBlank { img.attr("data-src") }
        return newMovieSearchResponse(title, href, TvType.NSFW) { posterUrl = poster }
    }

    private suspend fun list(url: String): List<SearchResponse> =
        app.get(url).document.select("div.thumb-list__item, div.video-thumb")
            .mapNotNull { it.toResult() }.distinctBy { it.url }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) "$mainUrl${request.data}" else "$mainUrl${request.data}/$page"
        val items = list(url)
        return newHomePageResponse(HomePageList(request.name, items, true), hasNext = items.isNotEmpty())
    }

    override suspend fun search(query: String): List<SearchResponse> =
        list("$mainUrl/gay/search/${URLEncoder.encode(query, "UTF-8").replace("+", "%20")}")

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url).document
        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?: doc.selectFirst("h1")?.text() ?: return null
        return newMovieLoadResponse(title.trim(), url, TvType.NSFW, url) {
            posterUrl = doc.selectFirst("meta[property=og:image]")?.attr("content")
            plot = doc.selectFirst("meta[property=og:description]")?.attr("content")
            tags = doc.select("a[href*=/tags/], a[href*=/categories/]").map { it.text().trim() }
                .filter { it.isNotBlank() }.distinct().take(20)
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit,
    ): Boolean {
        val page = app.get(data).text.replace("\\/", "/")
        var found = false

        // Master HLS playlist (preferred: gives every quality).
        Regex("""https://[^"'\s]+?\.m3u8[^"'\s]*""").findAll(page)
            .map { it.value }.distinct().firstOrNull()?.let { hls ->
                M3u8Helper.generateM3u8(name, hls, "$mainUrl/").forEach(callback)
                found = true
            }

        // Progressive MP4 fallbacks: {"quality":"720p","url":"https://...mp4"}
        Regex(""""quality"\s*:\s*"(\d+)p"\s*,\s*"url"\s*:\s*"(https://[^"]+?\.mp4[^"]*)"""")
            .findAll(page).distinctBy { it.groupValues[2] }.forEach { m ->
                callback(newExtractorLink(name, "$name MP4 ${m.groupValues[1]}p", m.groupValues[2], ExtractorLinkType.VIDEO) {
                    referer = "$mainUrl/"
                    quality = m.groupValues[1].toIntOrNull() ?: Qualities.Unknown.value
                })
                found = true
            }
        return found
    }
}
