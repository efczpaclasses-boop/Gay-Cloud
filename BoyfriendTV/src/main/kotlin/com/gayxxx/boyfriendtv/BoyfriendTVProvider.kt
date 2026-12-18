package com.gayxxx.boyfriendtv

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element
import java.net.URLEncoder

class BoyfriendTVProvider : MainAPI() {
    override var mainUrl = "https://www.boyfriendtv.com"
    override var name = "BoyfriendTV"
    override var lang = "en"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.NSFW)
    override val vpnStatus = VPNStatus.MightBeNeeded

    override val mainPage = mainPageOf(
        "/videos/newest/" to "Newest",
        "/videos/popular/" to "Popular",
        "/videos/top-rated/" to "Top Rated",
    )

    private fun Element.toResult(): SearchResponse? {
        val link: Element = selectFirst("a[href*=/videos/]") ?: return null
        val href = fixUrlNull(link.attr("href")) ?: return null
        // Skip listing links like /videos/newest/ — real videos have a numeric id.
        if (!Regex("/videos/\\d+").containsMatchIn(href)) return null
        val img: Element? = selectFirst("img")
        val title = link.attr("title").ifBlank { img?.attr("alt").orEmpty() }
            .ifBlank { link.text() }.trim().ifBlank { return null }
        val poster = img?.let { i ->
            listOf("data-src", "data-original", "src").map { i.attr(it) }
                .firstOrNull { it.startsWith("http") || it.startsWith("//") }
        }?.let { fixUrl(it) }
        return newMovieSearchResponse(title, href, TvType.NSFW) { posterUrl = poster }
    }

    private suspend fun list(url: String): List<SearchResponse> =
        app.get(url).document.select("li.media-item, div.media-item, li.js-pop, div.thumb")
            .mapNotNull { it.toResult() }.distinctBy { it.url }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page <= 1) "$mainUrl${request.data}" else "$mainUrl${request.data}$page/"
        val items = list(url)
        return newHomePageResponse(HomePageList(request.name, items, true), hasNext = items.isNotEmpty())
    }

    override suspend fun search(query: String): List<SearchResponse> =
        list("$mainUrl/search/?q=${URLEncoder.encode(query, "UTF-8")}")

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        val doc = app.get(url).document
        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")
            ?: doc.selectFirst("h1")?.text() ?: return null
        return newMovieLoadResponse(title.trim(), url, TvType.NSFW, url) {
            posterUrl = doc.selectFirst("meta[property=og:image]")?.attr("content")
            plot = doc.selectFirst("meta[property=og:description]")?.attr("content")
            tags = doc.select("a[href*=/tags/]").map { it.text().trim() }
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

        // Player config: sources = [{"src":"https://...mp4","desc":"720p",...}]
        Regex(""""src"\s*:\s*"(https://[^"]+?\.(?:mp4|m3u8)[^"]*)"[^}]*?"desc"\s*:\s*"(\d+)p""")
            .findAll(page).distinctBy { it.groupValues[1] }.forEach { m ->
                val src = m.groupValues[1]
                val type = if (src.contains(".m3u8")) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                callback(newExtractorLink(name, "$name ${m.groupValues[2]}p", src, type) {
                    referer = "$mainUrl/"
                    quality = m.groupValues[2].toIntOrNull() ?: Qualities.Unknown.value
                })
                found = true
            }

        // Fallback: <video><source src=...> or any direct media URL in the page.
        if (!found) {
            Regex("""https://[^"'\s]+?\.(?:mp4|m3u8)[^"'\s]*""").findAll(page)
                .map { it.value }.distinct().forEach { src ->
                    val type = if (src.contains(".m3u8")) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                    callback(newExtractorLink(name, name, src, type) {
                        referer = "$mainUrl/"
                        quality = Qualities.Unknown.value
                    })
                    found = true
                }
        }
        return found
    }
}
