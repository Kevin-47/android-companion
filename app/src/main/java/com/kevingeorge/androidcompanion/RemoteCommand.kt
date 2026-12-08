package com.kevingeorge.androidcompanion

/**
 * Structured remote control command sent from Android to windows-companion
 * inside a [CompanionMessage] with [CompanionMessage.MessageType.COMMAND].
 * Author: kevingeorge
 */
data class RemoteCommand(
    val action: CommandAction,
    val value: String = ""
) {
    enum class CommandAction(val wireName: String) {
        MEDIA_PLAY_PAUSE("media_play_pause"),
        MEDIA_NEXT("media_next"),
        MEDIA_PREV("media_prev"),
        VOLUME_SET("volume_set"),
        VOLUME_MUTE("volume_mute"),
        LOCK_PC("lock_pc"),
        SLEEP_PC("sleep_pc"),
        OPEN_URL("open_url");

        companion object {
            fun fromWireName(value: String?): CommandAction? =
                entries.firstOrNull { it.wireName.equals(value, ignoreCase = true) }
        }
    }

    fun toJson(): String = JsonCodec.buildFlatObject(
        "action" to action.wireName,
        "value" to value
    )

    companion object {
        fun decode(raw: String): RemoteCommand? {
            val fields = JsonCodec.parseFlatObject(raw) ?: return null
            val action = CommandAction.fromWireName(fields["action"]) ?: return null
            return RemoteCommand(
                action = action,
                value = fields["value"].orEmpty()
            )
        }
    }
}
