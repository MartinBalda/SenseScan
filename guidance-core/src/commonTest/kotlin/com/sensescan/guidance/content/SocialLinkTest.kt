package com.sensescan.guidance.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Messaging and social network links are recognized by their own domain and path shape, so the
 * result can say what they open and whose they are. Sample numbers and names only.
 */
class SocialLinkTest {

    private fun social(url: String): SocialLink? = (webLinkOf(url) as? ScannedContent.WebLink)?.let(::socialLinkOf)

    @Test
    fun `a WhatsApp link to a number is a chat with that number and its message`() {
        assertEquals(SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT, "+5491112345678"), social("https://wa.me/5491112345678"))
        assertEquals(
            SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT, "+5491112345678", "Hola, quiero información"),
            social("https://wa.me/5491112345678?text=Hola%2C%20quiero%20informaci%C3%B3n"),
        )
        assertEquals(
            SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT, "+5491112345678", "Hola che"),
            social("https://api.whatsapp.com/send?phone=5491112345678&text=Hola+che"),
        )
        assertEquals(SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT), social("https://wa.me/message/ABCDEFGHIJ1"))
        assertEquals(SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.GROUP_INVITE), social("https://chat.whatsapp.com/AbCdEf123456"))
    }

    @Test
    fun `a WhatsApp contact QR is a chat with no name`() {
        assertEquals(SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT), social("https://wa.me/qr/ABCDEFGHIJKL1"))
    }

    @Test
    fun `a plus sign before the number of a send link is kept`() {
        assertEquals(
            SocialLink(SocialNetwork.WHATSAPP, SocialLinkKind.CHAT, "+5491112345678"),
            social("https://api.whatsapp.com/send?phone=+5491112345678"),
        )
    }

    @Test
    fun `a Telegram link names the user or says it is a group invite`() {
        assertEquals(SocialLink(SocialNetwork.TELEGRAM, SocialLinkKind.CHAT, "@panaderia_lola"), social("https://t.me/panaderia_lola"))
        assertEquals(SocialLink(SocialNetwork.TELEGRAM, SocialLinkKind.GROUP_INVITE), social("https://t.me/+AbCdEf123456"))
        assertEquals(SocialLink(SocialNetwork.TELEGRAM, SocialLinkKind.GROUP_INVITE), social("https://t.me/joinchat/AbCdEf123456"))
    }

    @Test
    fun `social network profiles pages and channels name whose they are`() {
        assertEquals(SocialLink(SocialNetwork.INSTAGRAM, SocialLinkKind.PROFILE, "@panaderia.lola"), social("https://www.instagram.com/panaderia.lola/"))
        assertEquals(SocialLink(SocialNetwork.FACEBOOK, SocialLinkKind.PAGE, "panaderialola"), social("https://m.facebook.com/panaderialola"))
        assertEquals(SocialLink(SocialNetwork.TIKTOK, SocialLinkKind.PROFILE, "@panaderia.lola"), social("https://www.tiktok.com/@panaderia.lola"))
        assertEquals(SocialLink(SocialNetwork.X, SocialLinkKind.PROFILE, "@lola_pan"), social("https://x.com/lola_pan"))
        assertEquals(SocialLink(SocialNetwork.X, SocialLinkKind.PROFILE, "@lola_pan"), social("https://twitter.com/lola_pan"))
        assertEquals(SocialLink(SocialNetwork.LINKEDIN, SocialLinkKind.PROFILE), social("https://www.linkedin.com/in/lola-perez-1234/"))
        assertEquals(SocialLink(SocialNetwork.LINKEDIN, SocialLinkKind.PAGE), social("https://www.linkedin.com/company/panaderia-lola"))
        assertEquals(SocialLink(SocialNetwork.YOUTUBE, SocialLinkKind.CHANNEL, "@panaderialola"), social("https://www.youtube.com/@panaderialola"))
        assertEquals(SocialLink(SocialNetwork.YOUTUBE, SocialLinkKind.VIDEO), social("https://www.youtube.com/watch?v=abcdefghijk"))
        assertEquals(SocialLink(SocialNetwork.YOUTUBE, SocialLinkKind.VIDEO), social("https://youtu.be/abcdefghijk"))
    }

    @Test
    fun `links with no clear shape stay plain links`() {
        assertNull(social("https://www.instagram.com/p/ABC123/"))
        assertNull(social("https://www.instagram.com/"))
        assertNull(social("https://x.com/lola_pan/status/123456"))
        assertNull(social("https://www.facebook.com/share/abc123"))
        assertNull(social("https://t.me/panaderia_lola/42"))
        assertNull(social("https://wa.me/12"))
        assertNull(social("https://www.example.com/panaderia"))
    }

    @Test
    fun `a look-alike or insecure link is never recognized`() {
        assertNull(social("https://wa.me.example.com/5491112345678"))
        assertNull(social("https://instagram.com.example.com/panaderia.lola"))
        assertNull(social("https://instagram.com@example.com/panaderia.lola"))
        assertNull(social("http://wa.me/5491112345678"))
    }
}
