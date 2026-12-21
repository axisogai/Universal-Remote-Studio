package com.axisogai.universalremote

/** Roku ECP keys intentionally limited to common navigation and media controls. */
enum class RokuEcpKey(val endpoint: String) {
    UP("Up"),
    DOWN("Down"),
    LEFT("Left"),
    RIGHT("Right"),
    SELECT("Select"),
    BACK("Back"),
    HOME("Home"),
    INFO("Info"),
    PLAY("Play"),
    REV("Rev"),
    FWD("Fwd"),
    INSTANT_REPLAY("InstantReplay")
}
