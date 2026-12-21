package com.axisogai.universalremote

/**
 * Validates the fixed Roku ECP HTTP response before its XML body reaches the
 * platform parser. Kept free of Android APIs so protocol framing is unit-testable.
 */
internal object RokuHttpResponseParser {
    fun requireSuccessfulBody(response: String): String {
        val separator = response.indexOf("\r\n\r\n")
        require(separator > 0) { "Resposta HTTP inválida." }

        val headerBlock = response.substring(0, separator)
        val statusLine = headerBlock.substringBefore("\r\n")
        require(STATUS_LINE.matches(statusLine)) {
            "O Roku recusou a consulta ou não respondeu com HTTP 200."
        }

        val body = response.substring(separator + 4)
        require(body.isNotBlank()) { "Resposta do Roku sem conteúdo." }
        return body
    }

    private val STATUS_LINE = Regex("HTTP/1\\.[01] 200(?: .*)?")
}
