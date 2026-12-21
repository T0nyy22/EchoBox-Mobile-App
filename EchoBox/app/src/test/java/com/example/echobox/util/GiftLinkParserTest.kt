package com.example.echobox.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GiftLinkParserTest {
    @Test
    fun validLink_returnsNameAndCode() {
        val result = GiftLinkParser.parse("echobox://gift?name=Spotify&code=ABCD-1234")

        assertNotNull(result)
        assertEquals("Spotify", result!!.giftName)
        assertEquals("ABCD-1234", result.giftCode)
    }

    @Test
    fun validLink_percentEncodedSpacesAreDecoded() {
        val result = GiftLinkParser.parse("echobox://gift?name=Spotify%20Premium&code=XYZ%2F99")

        assertEquals("Spotify Premium", result!!.giftName)
        assertEquals("XYZ/99", result.giftCode)
    }

    @Test
    fun validLink_plusIsDecodedAsSpace() {
        val result = GiftLinkParser.parse("echobox://gift?name=Coffee+Voucher&code=C1")

        assertEquals("Coffee Voucher", result!!.giftName)
    }

    @Test
    fun validLink_parameterOrderDoesNotMatter() {
        val result = GiftLinkParser.parse("echobox://gift?code=C-7&name=Book")

        assertEquals(GiftLink("Book", "C-7"), result)
    }

    @Test
    fun validLink_extraParametersAndFragmentAreIgnored() {
        val result = GiftLinkParser.parse("echobox://gift?name=Book&code=C-7&utm=store#top")

        assertEquals(GiftLink("Book", "C-7"), result)
    }

    @Test
    fun validLink_schemeAndHostAreCaseInsensitive_andWhitespaceIsTrimmed() {
        val result = GiftLinkParser.parse("  EchoBox://GIFT/?name=Book&code=C-7  ")

        assertEquals(GiftLink("Book", "C-7"), result)
    }

    @Test
    fun validLink_firstDuplicateParameterWins() {
        val result = GiftLinkParser.parse("echobox://gift?name=First&name=Second&code=C1")

        assertEquals("First", result!!.giftName)
    }

    // ---------- empty / null ----------

    @Test
    fun nullLink_returnsNull() {
        assertNull(GiftLinkParser.parse(null))
    }

    @Test
    fun emptyLink_returnsNull() {
        assertNull(GiftLinkParser.parse(""))
    }

    @Test
    fun blankLink_returnsNull() {
        assertNull(GiftLinkParser.parse("   "))
    }

    // ---------- broken links ----------

    @Test
    fun randomText_returnsNull() {
        assertNull(GiftLinkParser.parse("this is not a link"))
    }

    @Test
    fun wrongScheme_returnsNull() {
        assertNull(GiftLinkParser.parse("https://gift?name=Book&code=C1"))
    }

    @Test
    fun wrongHost_returnsNull() {
        assertNull(GiftLinkParser.parse("echobox://store?name=Book&code=C1"))
    }

    @Test
    fun extraPathAfterHost_returnsNull() {
        assertNull(GiftLinkParser.parse("echobox://gift/extra?name=Book&code=C1"))
    }

    @Test
    fun noQueryString_returnsNull() {
        assertNull(GiftLinkParser.parse("echobox://gift"))
    }

    @Test
    fun missingCode_returnsNull() {
        assertNull(GiftLinkParser.parse("echobox://gift?name=Book"))
    }

    @Test
    fun missingName_returnsNull() {
        assertNull(GiftLinkParser.parse("echobox://gift?code=C1"))
    }

    @Test
    fun blankCode_returnsNull() {
        assertNull(GiftLinkParser.parse("echobox://gift?name=Book&code="))
        assertNull(GiftLinkParser.parse("echobox://gift?name=Book&code=%20%20"))
    }

    @Test
    fun parameterWithoutEqualsSign_returnsNull() {
        assertNull(GiftLinkParser.parse("echobox://gift?name&code"))
    }

    @Test
    fun invalidPercentEncoding_returnsNull() {
        assertNull(GiftLinkParser.parse("echobox://gift?name=Book&code=%ZZ"))
    }
}