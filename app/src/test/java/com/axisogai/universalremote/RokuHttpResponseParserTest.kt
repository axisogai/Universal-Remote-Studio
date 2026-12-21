package com.axisogai.universalremote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RokuHttpResponseParserTest {
    @Test
    fun extractsBodyFromHttp200Response() {
        val body = "<device-info><model-name>Roku Ultra</model-name></device-info>"
        val response = "HTTP/1.1 200 OK\r\nContent-Type: application/xml\r\nConnection: close\r\n\r\n$body"
        assertEquals(body, RokuHttpResponseParser.requireSuccessfulBody(response))
    }

    @Test
    fun acceptsHttp10Success() {
        assertEquals("<root/>", RokuHttpResponseParser.requireSuccessfulBody(
            "HTTP/1.0 200 OK\r\n\r\n<root/>"
        ))
    }

    @Test
    fun acceptsSuccessfulKeypressResponseWithoutBody() {
        assertEquals(200, RokuHttpResponseParser.requireSuccessfulStatus(
            "HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n"
        ))
    }

    @Test
    fun rejectsNonSuccessKeypressStatus() {
        assertThrows(IllegalArgumentException::class.java) {
            RokuHttpResponseParser.requireSuccessfulStatus(
                "HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n"
            )
        }
    }

    @Test
    fun rejectsNonSuccessStatus() {
        assertThrows(IllegalArgumentException::class.java) {
            RokuHttpResponseParser.requireSuccessfulBody(
                "HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n"
            )
        }
    }

    @Test
    fun rejectsStatusCodeEmbeddedInOtherCode() {
        assertThrows(IllegalArgumentException::class.java) {
            RokuHttpResponseParser.requireSuccessfulBody(
                "HTTP/1.1 1200 OK\r\n\r\n<root/>"
            )
        }
    }

    @Test
    fun rejectsMalformedFramingAndEmptyBody() {
        assertThrows(IllegalArgumentException::class.java) {
            RokuHttpResponseParser.requireSuccessfulBody("HTTP/1.1 200 OK\r\n<root/>")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RokuHttpResponseParser.requireSuccessfulBody("HTTP/1.1 200 OK\r\n\r\n  ")
        }
    }
}
