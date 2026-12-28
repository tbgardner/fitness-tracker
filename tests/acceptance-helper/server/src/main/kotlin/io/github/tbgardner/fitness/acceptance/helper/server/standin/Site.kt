package io.github.tbgardner.fitness.acceptance.helper.server.standin

import java.io.File

/**
 * What the stand-in serves for a page address: the pages of `web/` and the web app, the way CloudFront does (PLAN-007/TASK-2,
 * ARCH-007 §3.1, D-1, D-7). No network, no AWS service.
 *
 * [HOME_PAGE] is the layout of the deployment and the default (the home page at the top, the web app in `/app/`, PLAN-007/TASK-23);
 * [ROOT_APP] is the earlier one (the web app at the root), kept for runs against an older deployment.
 */
enum class SiteLayout {
    ROOT_APP,
    HOME_PAGE,
    ;

    companion object {
        /** STANDIN_LAYOUT: `home-page` (default, also when empty) or `root-app`; null for any other value. */
        fun parse(value: String?): SiteLayout? = when (value?.trim().orEmpty().ifEmpty { "home-page" }) {
            "root-app" -> ROOT_APP
            "home-page" -> HOME_PAGE
            else -> null
        }
    }
}

/** STANDIN_WWW_REDIRECTS: `own-origin` is true, unset or empty is false; null for any other value (FLC-151). */
internal fun parseWwwRedirects(value: String?): Boolean? = when (value?.trim().orEmpty()) {
    "" -> false
    "own-origin" -> true
    else -> null
}

/** An answer for a page address: [file] is sent with status 200, [location] makes it a 301, neither is a 404. */
data class SiteAnswer(val status: Int, val file: File? = null, val location: String? = null)

/**
 * [appDir] is the web app's build folder (null: no web app). [pagesDir] is the repository's `web/` folder (null: no pages); the files
 * of its sub-folders are published at the top, as the CDK's one upload does. [wwwOrigin] is where a `www.` host leads (FLC-151: the
 * stand-in's own web address, so a local run can follow it); null: to the same host without `www.`, over https, as deployed.
 */
class Site(private val layout: SiteLayout, private val appDir: File?, pagesDir: File?, private val wwwOrigin: String? = null) {
    private val pages: Map<String, File> =
        pagesDir?.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
            .flatMap { dir -> dir.listFiles { f -> f.isFile }.orEmpty().toList() }
            .associateBy { it.name }

    /** The answer for [host] and [path] (with [rawQuery], kept by a redirect), or null when the web app's fallback applies (today's layout only). */
    fun answer(host: String, path: String, rawQuery: String?): SiteAnswer? {
        val query = rawQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
        // The redirect host leads to the web host with the same path and query, then the rules below (ARCH-003 D-3).
        if (host.substringBefore(':').lowercase().startsWith("www.")) {
            val origin = wwwOrigin ?: "https://${host.substringBefore(':').substring(4)}"
            return SiteAnswer(301, location = "$origin$path$query")
        }
        when (path) {
            "/privacy", "/privacy/" -> return page("privacy.html")
            "/about", "/about/" -> return page("about.html")
        }
        return when (layout) {
            SiteLayout.ROOT_APP -> rootApp(path)
            SiteLayout.HOME_PAGE -> homePage(path, query)
        }
    }

    /** Today's layout answers an address nothing else answers with the web app's start page. */
    fun fallback(): File? = appFile("index.html")

    private fun page(name: String): SiteAnswer = pages[name]?.let { SiteAnswer(200, it) } ?: SiteAnswer(404)

    private fun appFile(relative: String): File? {
        val dir = appDir ?: return null
        val file = File(dir, relative).canonicalFile
        return file.takeIf { it.path.startsWith(dir.canonicalPath + File.separator) && it.isFile }
    }

    private fun rootApp(path: String): SiteAnswer? {
        if (path == "/") return appFile("index.html")?.let { SiteAnswer(200, it) } ?: SiteAnswer(404)
        pages[path.removePrefix("/")]?.let { return SiteAnswer(200, it) }
        return appFile(path.removePrefix("/"))?.let { SiteAnswer(200, it) }
    }

    private fun homePage(path: String, query: String): SiteAnswer {
        if (path == "/") return page("about.html")
        if (path == "/app") return SiteAnswer(301, location = "/app/$query")
        if (path == "/app/") return appFile("index.html")?.let { SiteAnswer(200, it) } ?: SiteAnswer(404)
        if (path.startsWith("/app/")) return appFile(path.removePrefix("/app/"))?.let { SiteAnswer(200, it) } ?: SiteAnswer(404)
        return pages[path.removePrefix("/")]?.let { SiteAnswer(200, it) } ?: SiteAnswer(404)
    }
}
