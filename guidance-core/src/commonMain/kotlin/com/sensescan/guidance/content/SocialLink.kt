package com.sensescan.guidance.content

/** A messaging app or social network whose links [socialLinkOf] recognizes. [displayName] is its brand name. */
enum class SocialNetwork(val displayName: String) {
    WHATSAPP("WhatsApp"),
    TELEGRAM("Telegram"),
    INSTAGRAM("Instagram"),
    FACEBOOK("Facebook"),
    TIKTOK("TikTok"),
    X("X"),
    LINKEDIN("LinkedIn"),
    YOUTUBE("YouTube"),
}

/** What a recognized social link opens. */
enum class SocialLinkKind { CHAT, GROUP_INVITE, PROFILE, PAGE, CHANNEL, VIDEO }

/**
 * What a messaging or social network link opens ([kind]) and whose it is: [name] is a phone number
 * (`+` and digits) for a WhatsApp chat, a handle (`@user`) or a page name, null when the link names
 * nobody. [message] is a WhatsApp link's pre-filled text, capped.
 */
data class SocialLink(
    val network: SocialNetwork,
    val kind: SocialLinkKind,
    val name: String? = null,
    val message: String? = null,
)

private val PHONE_DIGITS = Regex("""\+?\d{6,15}""")
private val TELEGRAM_USER = Regex("""[A-Za-z][A-Za-z0-9_]{3,31}""")
private val INSTAGRAM_USER = Regex("""[A-Za-z0-9._]{1,30}""")
private val FACEBOOK_NAME = Regex("""[A-Za-z0-9.]{5,50}""")
private val TIKTOK_USER = Regex("""@[A-Za-z0-9._]{2,24}""")
private val X_USER = Regex("""[A-Za-z0-9_]{1,15}""")
private val YOUTUBE_HANDLE = Regex("""@[A-Za-z0-9._-]{3,30}""")
private val LINK_TOKEN = Regex("""[A-Za-z0-9_-]{4,64}""")

private val INSTAGRAM_RESERVED = setOf("p", "reel", "reels", "explore", "stories", "accounts", "tv", "direct", "about", "legal", "developer")
private val FACEBOOK_RESERVED = setOf(
    "profile.php", "pages", "groups", "events", "watch", "share", "sharer", "story.php", "photo", "photo.php",
    "permalink.php", "login", "help", "marketplace", "reel", "videos", "gaming", "home.php", "messages",
)
private val X_RESERVED = setOf("home", "i", "intent", "search", "explore", "share", "hashtag", "settings", "messages", "notifications", "login", "signup", "tos", "privacy")
private val TELEGRAM_RESERVED = setOf("share", "addstickers", "addemoji", "proxy", "socks", "setlanguage", "login", "iv")

/**
 * The [SocialLink] of [link], or null when it is not one this recognizes. Only a secure link whose
 * registrable domain is the network's own is read, so a look-alike or an insecure link keeps its
 * plain link sentence and warnings; a name is kept only when it matches that network's own
 * character rules. A link with no clear shape (a single post, a share link) is not recognized.
 */
fun socialLinkOf(link: ScannedContent.WebLink): SocialLink? {
    if (!link.secure) return null
    val domain = link.registrableDomain ?: link.host.removePrefix("www.")
    val (segments, query) = pathAndQuery(link.url) ?: return null
    return when (domain) {
        "wa.me" -> whatsAppShortLink(segments, query)

        "whatsapp.com" -> whatsAppLink(link.host, segments, query)

        "t.me", "telegram.me" -> telegramLink(segments)

        "instagram.com" -> single(segments)?.takeIf { it.lowercase() !in INSTAGRAM_RESERVED && INSTAGRAM_USER.matches(it) }
            ?.let { SocialLink(SocialNetwork.INSTAGRAM, SocialLinkKind.PROFILE, "@$it") }

        "facebook.com", "fb.com" -> single(segments)?.takeIf { it.lowercase() !in FACEBOOK_RESERVED && FACEBOOK_NAME.matches(it) }
            ?.let { SocialLink(SocialNetwork.FACEBOOK, SocialLinkKind.PAGE, it) }

        "tiktok.com" -> tikTokLink(segments)

        "x.com", "twitter.com" -> single(segments)?.takeIf { it.lowercase() !in X_RESERVED && X_USER.matches(it) }
            ?.let { SocialLink(SocialNetwork.X, SocialLinkKind.PROFILE, "@$it") }

        "linkedin.com" -> linkedInLink(segments)

        "youtube.com" -> youTubeLink(segments, query)

        "youtu.be" -> single(segments)?.takeIf { LINK_TOKEN.matches(it) }?.let { SocialLink(SocialNetwork.YOUTUBE, SocialLinkKind.VIDEO) }

        else -> null
    }
}

private fun whatsAppShortLink(segments: List<String>, query: Map<String, String>): SocialLink? = when {
    segments.isEmpty() -> SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT)

    // A business message link and WhatsApp's own contact QR name nobody in the link itself.
    segments.size == 2 && segments[0] in setOf("message", "qr") && LINK_TOKEN.matches(segments[1]) ->
        SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT)

    else -> single(segments)?.let { whatsAppChat(it, query["text"]) }
}

private fun whatsAppLink(host: String, segments: List<String>, query: Map<String, String>): SocialLink? = when {
    host == "chat.whatsapp.com" -> single(segments)?.takeIf { LINK_TOKEN.matches(it) }
        ?.let { SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.GROUP_INVITE) }

    segments == listOf("send") -> query["phone"]?.let { whatsAppChat(it, query["text"]) }
        ?: SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT, message = capped(query["text"]))

    else -> null
}

// A query's unencoded '+' was read as a space, so `phone=+549...` arrives as " 549..."; trimming keeps it.
private fun whatsAppChat(phone: String, text: String?): SocialLink? =
    phone.trim().takeIf { PHONE_DIGITS.matches(it) }
        ?.let { SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT, "+" + it.removePrefix("+"), capped(text)) }

private fun telegramLink(segments: List<String>): SocialLink? = when {
    segments.size == 2 && segments[0] == "joinchat" && LINK_TOKEN.matches(segments[1]) ->
        SocialLink(SocialNetwork.TELEGRAM, SocialLinkKind.GROUP_INVITE)

    else -> single(segments)?.let { segment ->
        when {
            segment.startsWith("+") && LINK_TOKEN.matches(segment.substring(1)) -> SocialLink(SocialNetwork.TELEGRAM, SocialLinkKind.GROUP_INVITE)
            segment.lowercase() !in TELEGRAM_RESERVED && TELEGRAM_USER.matches(segment) -> SocialLink(SocialNetwork.TELEGRAM, SocialLinkKind.CHAT, "@$segment")
            else -> null
        }
    }
}

private fun tikTokLink(segments: List<String>): SocialLink? {
    val user = segments.firstOrNull()?.takeIf { TIKTOK_USER.matches(it) } ?: return null
    return when {
        segments.size == 1 -> SocialLink(SocialNetwork.TIKTOK, SocialLinkKind.PROFILE, user)
        segments.size == 3 && segments[1] == "video" && segments[2].all { it.isDigit() } -> SocialLink(SocialNetwork.TIKTOK, SocialLinkKind.VIDEO, user)
        else -> null
    }
}

private fun linkedInLink(segments: List<String>): SocialLink? = when {
    segments.size == 2 && segments[0] == "in" -> SocialLink(SocialNetwork.LINKEDIN, SocialLinkKind.PROFILE)
    segments.size == 2 && segments[0] == "company" -> SocialLink(SocialNetwork.LINKEDIN, SocialLinkKind.PAGE)
    else -> null
}

private fun youTubeLink(segments: List<String>, query: Map<String, String>): SocialLink? = when {
    segments == listOf("watch") && query["v"]?.let { LINK_TOKEN.matches(it) } == true -> SocialLink(SocialNetwork.YOUTUBE, SocialLinkKind.VIDEO)

    segments.size == 2 && segments[0] == "shorts" && LINK_TOKEN.matches(segments[1]) -> SocialLink(SocialNetwork.YOUTUBE, SocialLinkKind.VIDEO)

    segments.size == 2 && segments[0] == "channel" -> SocialLink(SocialNetwork.YOUTUBE, SocialLinkKind.CHANNEL)

    segments.isNotEmpty() && segments.size <= 2 && YOUTUBE_HANDLE.matches(segments[0]) ->
        SocialLink(SocialNetwork.YOUTUBE, SocialLinkKind.CHANNEL, segments[0])

    else -> null
}

/** The only path segment, or null when there is not exactly one. */
private fun single(segments: List<String>): String? = segments.singleOrNull()

/**
 * The non-empty path segments (percent-decoded) and the query parameters (first value wins, `+`
 * read as a space, percent-decoded) of [url], or null when they cannot be decoded. The authority
 * is skipped exactly as [linkHostOf] skips it, backslashes included.
 */
private fun pathAndQuery(url: String): Pair<List<String>, Map<String, String>>? {
    val normalized = url.replace('\\', '/')
    val afterScheme = normalized.substringAfter("://", missingDelimiterValue = "")
    val pathStart = afterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
    if (pathStart == -1) return emptyList<String>() to emptyMap()
    val rest = afterScheme.substring(pathStart).substringBefore('#')
    val path = rest.substringBefore('?')
    val queryText = if ('?' in rest) rest.substringAfter('?') else ""
    val segments = path.split('/').filter { it.isNotEmpty() }.map { percentDecodeOrNull(it) ?: return null }
    val query = LinkedHashMap<String, String>()
    for (pair in queryText.split('&')) {
        if (pair.isEmpty()) continue
        val key = pair.substringBefore('=')
        val value = percentDecodeOrNull(pair.substringAfter('=', missingDelimiterValue = "").replace('+', ' ')) ?: return null
        query.getOrPut(key) { value }
    }
    return segments to query
}
