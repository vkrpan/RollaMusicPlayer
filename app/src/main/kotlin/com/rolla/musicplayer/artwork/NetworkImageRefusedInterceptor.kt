package com.rolla.musicplayer.artwork

import coil.intercept.Interceptor
import coil.request.ErrorResult
import coil.request.ImageResult

/**
 * Coil [Interceptor] that refuses image data with an `http` or `https` scheme (Privacy first, LAN sync only).
 *
 * Coil 2 ships an OkHttp fetcher, and since tag sync the app holds INTERNET, so without this a URL that reached an
 * `AsyncImage` would be fetched from the network. Every image the app shows is local (per-track artwork values, files,
 * content uris), so network data is a bug: it returns an [ErrorResult] carrying [NetworkImageRefusedException] without
 * proceeding, and the placeholder drawn under every `AsyncImage` shows instead. RollaApp's loader runs it first.
 */
class NetworkImageRefusedInterceptor : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        return if (isNetworkData(request.data)) {
            ErrorResult(null, request, NetworkImageRefusedException())
        } else {
            chain.proceed(request)
        }
    }
}

/**
 * True when [data]'s text form has an `http` or `https` scheme, in any letter case and after leading blanks. That
 * covers a String, an `android.net.Uri`, an OkHttp `HttpUrl` and a `java.net` URL or URI alike, without naming them.
 */
internal fun isNetworkData(data: Any): Boolean {
    val scheme = data.toString().trimStart().substringBefore(':', missingDelimiterValue = "").lowercase()
    return scheme == "http" || scheme == "https"
}

/** The [ErrorResult] cause for refused network data. The message never holds the URL. */
class NetworkImageRefusedException : Exception("Rolla Music loads local images only: an http(s) image was refused")
