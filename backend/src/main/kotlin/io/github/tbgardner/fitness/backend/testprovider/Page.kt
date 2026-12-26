package io.github.tbgardner.fitness.backend.testprovider

/** The two providers the stand-in plays (ARCH-004 D-8). [path] is the first segment of its addresses. */
enum class Kind(val path: String, val label: String, val userNamePrefix: String) {
    APPLE("apple", "Apple", "TestApple_"),
    GOOGLE("google", "Google", "TestGoogle_"),
    ;

    companion object {
        fun ofPath(segment: String): Kind? = entries.firstOrNull { it.path == segment }
    }
}

/** What the authorize request carries through the page and back to Cognito. */
data class AuthorizeRequest(val clientId: String, val redirectUri: String, val state: String?, val nonce: String?)

fun escapeHtml(text: String): String =
    text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

private const val STYLE =
    "body{font-family:sans-serif;max-width:28rem;margin:2rem auto;padding:0 1rem}label{display:block;margin-top:1rem}" +
        "input[type=text],input[type=password]{width:100%;box-sizing:border-box;padding:.5rem}" +
        "button{margin:1.5rem .5rem 0 0;padding:.6rem 1.2rem}"

private fun document(title: String, body: String): String {
    val head = "<meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
    return "<!DOCTYPE html><html lang=\"en\"><head>$head<title>${escapeHtml(
        title,
    )}</title><style>$STYLE</style></head><body>$body</body></html>"
}

private fun hiddenField(name: String, value: String?): String {
    if (value == null) return ""
    return "<input type=\"hidden\" name=\"$name\" value=\"${escapeHtml(value)}\">"
}

private fun textField(label: String, id: String, type: String): String =
    "<label for=\"$id\">$label</label><input type=\"$type\" id=\"$id\" name=\"$id\" autocomplete=\"off\">"

private fun button(text: String, action: String, extra: String = ""): String =
    "<button type=\"submit\" name=\"action\" value=\"$action\"$extra>$text</button>"

/** The authorize page of ARCH-004 §3.2 "Test provider page": heading, three fields, two checkboxes (Apple has both), three buttons. */
fun renderAuthorizePage(kind: Kind, request: AuthorizeRequest): String {
    val hide = if (kind == Kind.APPLE) {
        "<label><input type=\"checkbox\" id=\"hide\" name=\"hide\"> Hide my email</label>"
    } else {
        ""
    }
    val buttons = button("Sign in", "signin") + button("Cancel", "cancel", " formnovalidate") + button("Fail", "fail", " formnovalidate")
    return document(
        "Test sign-in with ${kind.label}",
        "<h1>Test sign-in with ${kind.label}</h1>" +
            "<form method=\"post\" action=\"/${kind.path}/authorize\">" +
            hiddenField("client_id", request.clientId) + hiddenField("redirect_uri", request.redirectUri) +
            hiddenField("state", request.state) + hiddenField("nonce", request.nonce) +
            textField("Account id", "accountId", "text") + textField("Email", "email", "text") +
            textField("Access code", "accessCode", "password") +
            "<label><input type=\"checkbox\" id=\"verified\" name=\"verified\" checked> Email is verified</label>" +
            hide + "<div>$buttons</div></form>",
    )
}

/** A page that says why nothing happened; it holds no value the caller sent. */
fun messagePage(heading: String, text: String): String = document(heading, "<h1>${escapeHtml(heading)}</h1><p>${escapeHtml(text)}</p>")
