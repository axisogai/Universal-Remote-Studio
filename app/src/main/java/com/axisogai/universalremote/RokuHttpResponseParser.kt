package com.axisogai.universalremote

/**
 * Validates fixed Roku ECP HTTP responses. Kept free of Android APIs so
 * response framing can be covered by unit tests.
 */
internal object RokuHttpResponseParser {
    fun requireSuccessfulBody(response: String): String {
        requireSuccessfulStatus(response)
        val separator = response.indexOf("\r\n\r\n")
        val body = response.substring(separator + 4)
        require(body.isNotBlank()) { "Resposta do Roku sem conteúdo." }
        return body
    }

    fun requireSuccessfulStatus(response: String): Int {
        val separator = response.indexOf("\r\n\r\n")
        require(separator > 0) { "Resposta HTTP inválida." }
        val statusLine = response.substring(0, separator).substringBefore("\r\n")
        val match = STATUS_LINE.matchEntire(statusLine)
            ?: throw IllegalArgumentException("O Roku não respondeu com HTTP 200.")
        return match.groupValues[1].toInt()
    }

    private val STATUS_LINE = Regex("HTTP/1\\\\.[01] (200)(?: .*)?")
}
