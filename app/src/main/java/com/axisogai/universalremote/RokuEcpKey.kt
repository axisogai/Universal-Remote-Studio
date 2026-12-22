package com.axisogai.universalremote

/** Closed set of Roku ECP remote keys; TV-only keys are optional device capabilities. */
enum class RokuEcpKey(val endpoint: String) {
    UP("Up"), DOWN("Down"), LEFT("Left"), RIGHT("Right"), SELECT("Select"),
    BACK("Back"), HOME("Home"), INFO("Info"), PLAY("Play"), REV("Rev"), FWD("Fwd"),
    INSTANT_REPLAY("InstantReplay"), BACKSPACE("Backspace"), SEARCH("Search"), ENTER("Enter"),
    VOLUME_UP("VolumeUp"), VOLUME_DOWN("VolumeDown"), VOLUME_MUTE("VolumeMute"),
    POWER_OFF("PowerOff"), POWER_ON("PowerOn"), CHANNEL_UP("ChannelUp"), CHANNEL_DOWN("ChannelDown"),
    GUIDE("Guide"), INPUT_TUNER("InputTuner"), INPUT_HDMI_1("InputHDMI1"), INPUT_HDMI_2("InputHDMI2"),
    INPUT_HDMI_3("InputHDMI3"), INPUT_HDMI_4("InputHDMI4")
}
