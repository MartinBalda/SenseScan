package com.sensescan.guidance.audio

/**
 * Which sound the search makes while no code is in view («Sonido de búsqueda»). Whether it
 * sounds at all is [com.sensescan.guidance.channels.Channel.SEARCH_PING]; this only says which.
 *
 * [HIGH] is the synthesized ping of [planSearchTone], the default. [LOW] is a low wood block,
 * asked for by people with sound hypersensitivity and by those losing high frequencies.
 */
enum class SearchSound {
    HIGH,
    LOW,
    ;

    companion object {
        val DEFAULT: SearchSound = HIGH
    }
}
