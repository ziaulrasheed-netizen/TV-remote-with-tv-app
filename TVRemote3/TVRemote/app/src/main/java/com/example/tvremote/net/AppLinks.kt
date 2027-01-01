package com.example.tvremote.net

import java.net.URLEncoder

/**
 * Links that open apps on the TV. They only work if the app is installed
 * and supported on that TV; this connection cannot check either.
 */
object AppLinks {
    const val YOUTUBE = "vnd.youtube://"
    const val NETFLIX = "https://www.netflix.com/"
    const val PRIME_VIDEO = "https://www.primevideo.com/"

    fun youtubeSearch(query: String): String =
        "vnd.youtube://results?search_query=" + URLEncoder.encode(query, "UTF-8")
}
