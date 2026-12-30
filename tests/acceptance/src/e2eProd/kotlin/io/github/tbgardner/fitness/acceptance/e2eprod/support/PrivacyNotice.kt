package io.github.tbgardner.fitness.acceptance.e2eprod.support

/*
 * The privacy notice as the prod address serves it (PLAN-006/TASK-7; TST-006 e2e-prod: TC-8.1.2). One GET to https://fiare.app/privacy,
 * no account, no sign-in, no data (CP-003/NFR-6). The text and the version are read the way the infra level reads the file
 * (tests/acceptance/src/infra/support/pages.ts): the `privacy-notice-version` meta tag, the "Version" line and the text shown
 * on the page, with comments, scripts, styles and tags removed and white space collapsed.
 */

/** What the page says: its [version] (the meta tag), the date of its "Version" line, and the [text] shown. */
data class PrivacyNotice(val version: String?, val versionLine: String?, val text: String) {
    companion object {
        private val comments = Regex("<!--[\\s\\S]*?-->")
        private val meta = Regex("<meta\\s+name\\s*=\\s*\"privacy-notice-version\"\\s+content\\s*=\\s*\"([^\"]*)\"")
        private val line = Regex("<p>\\s*Version\\s+([^<\\s]+)\\s*</p>")
        private val scripts = Regex("<(script|style)\\b[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
        private val tags = Regex("<[^>]*>")

        /** The notice in [html], the body of the page. */
        fun parse(html: String): PrivacyNotice {
            val visible = html.replace(comments, "")
            val text = visible.replace(scripts, " ").replace(tags, " ").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()
            return PrivacyNotice(
                version = meta.find(visible)?.groupValues?.get(1),
                versionLine = line.find(visible)?.groupValues?.get(1),
                text = text,
            )
        }

        /** The notice at the prod address ([ProdAddresses.PRIVACY]), through [target]. Fails unless the answer is 200. */
        fun read(target: ProdTarget = ProdTarget.current): PrivacyNotice {
            val response = ProdDriver.get(ProdAddresses.PRIVACY, target)
            check(response.status == 200) { "the privacy address answered ${response.status}, not 200" }
            return parse(response.body)
        }
    }
}
