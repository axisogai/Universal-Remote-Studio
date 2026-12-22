package com.axisogai.universalremote

/**
 * Narrow policy boundary for the optional Fire TV ADB transport.
 *
 * This class does not connect to devices or send commands. It only accepts a
 * discovered private IPv4 target and maps a closed set of remote keys to fixed
 * Android key event commands. Never pass arbitrary text to an ADB shell.
 */
internal object FireTvAdbCommandPolicy {
    private val allowedPorts = 5555..5585

    fun validateTarget(host: String, port: Int): FireTvAdbTarget? {
        if (port !in allowedPorts) return null
        if (!isPrivateIpv4(host)) return null
        return FireTvAdbTarget(host, port)
    }

    fun commandFor(key: FireTvRemoteKey): String =
        "input keyevent ${key.androidKeyCode}"

    private fun isPrivateIpv4(value: String): Boolean {
        if (!value.matches(Regex("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}"))) return false
        val parts = value.split('.')
        val octets = parts.map { part ->
            val number = part.toIntOrNull()?.takeIf { it in 0..255 } ?: return false
            // Require canonical dotted-decimal notation; reject ambiguous leading-zero forms.
            if (part != number.toString()) return false
            number
        }
        return octets[0] == 10 ||
            (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168)
    }
}

internal data class FireTvAdbTarget(val host: String, val port: Int)

internal enum class FireTvRemoteKey(val androidKeyCode: Int) {
    DPAD_UP(19),
    DPAD_DOWN(20),
    DPAD_LEFT(21),
    DPAD_RIGHT(22),
    DPAD_CENTER(23),
    BACK(4),
    HOME(3),
    MENU(82),
    PLAY_PAUSE(85),
    REWIND(89),
    FAST_FORWARD(90),
    VOLUME_UP(24),
    VOLUME_DOWN(25),
    MUTE(164),
    POWER(26),
    SETTINGS(176),
    INFO(165),
    CHANNEL_UP(166),
    CHANNEL_DOWN(167),
    GUIDE(172),
    DIGIT_0(7), DIGIT_1(8), DIGIT_2(9), DIGIT_3(10), DIGIT_4(11),
    DIGIT_5(12), DIGIT_6(13), DIGIT_7(14), DIGIT_8(15), DIGIT_9(16)
}
