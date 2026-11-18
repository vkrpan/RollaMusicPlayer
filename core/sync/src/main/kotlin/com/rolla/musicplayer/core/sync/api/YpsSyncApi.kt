package com.rolla.musicplayer.core.sync.api

import com.rolla.musicplayer.core.sync.net.HttpExchange
import com.rolla.musicplayer.core.sync.net.PinnedHttps
import com.rolla.musicplayer.core.sync.net.RefusedAddressException
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.security.cert.CertificateException
import javax.inject.Inject

/**
 * The outcome of one call to YoutubePlaylistService's tag sync API. Every status YPS documents, and every way the call
 * can fail before an answer, is its own case; the API never throws for them. No case carries a token, the peer's
 * address or an exception message.
 */
sealed interface ApiResult<out T> {

    /** 2xx with a body that decoded. */
    data class Ok<T>(val value: T) : ApiResult<T>

    /** 401: no, malformed or unknown token (also a stored token that cannot be a header value; nothing is sent). */
    data object Unauthorized : ApiResult<Nothing>

    /** 403: not a private sender, a wrong pairing code, or another client's `clientId`; [error] is YPS's text. */
    data class Forbidden(val error: String?) : ApiResult<Nothing>

    /** 409: `registry not seeded`; the owner runs `--import-tags` on the PC first. */
    data object NotSeeded : ApiResult<Nothing>

    /** 410: the pairing code expired. */
    data object PairingExpired : ApiResult<Nothing>

    /**
     * 400, 413, 415 and any other status that is neither 2xx, 5xx nor one of the above; [error] is YPS's text. Also a
     * local refusal made without connecting, with a null [error]: 400 for a pairing code or device name that breaks
     * YPS's rule, 413 for a sync body over 4 MiB.
     */
    data class Rejected(val status: Int, val error: String?) : ApiResult<Nothing>

    /** 429: too many failed pairing attempts; [retryAfterSeconds] from `Retry-After` when it is a number. */
    data class RateLimited(val retryAfterSeconds: Long?) : ApiResult<Nothing>

    /** 5xx. */
    data object ServerError : ApiResult<Nothing>

    /** 2xx whose body does not decode. */
    data object Malformed : ApiResult<Nothing>

    /** The server's certificate is not the one paired with (or was refused as a certificate at all). */
    data object PinMismatch : ApiResult<Nothing>

    /** The host resolved to an address outside the private ranges; nothing was sent. */
    data object RefusedAddress : ApiResult<Nothing>

    /**
     * DNS, connect, timeout, reset, an oversized answer, or another platform runtime failure while sending (an Android
     * `HttpURLConnection` can throw `IllegalArgumentException` or `SecurityException`); [reason] is the exception's
     * simple class name only.
     */
    data class Unreachable(val reason: String) : ApiResult<Nothing>
}

/**
 * The tag sync API's three calls. [YpsSyncApi] is the real client (Hilt binds it); the engine's tests use a fake. No
 * call throws for a failed exchange: every outcome is an [ApiResult] (a [CancellationException] is the caller's
 * cancellation and is rethrown).
 */
interface TagSyncApi {

    /** `GET /tags/revision`: the cheap change check. */
    suspend fun revision(endpoint: SyncEndpoint, token: String): ApiResult<RevisionResponse>

    /** `POST /tags/sync`: sends the phone's lists and gets the merged ones back. */
    suspend fun sync(endpoint: SyncEndpoint, token: String, request: SyncRequest): ApiResult<SyncResponse>

    /** `POST /pairing/complete` with the owner's [code] (no token: the code is the credential). */
    suspend fun completePairing(endpoint: SyncEndpoint, code: String, deviceName: String): ApiResult<PairingResponse>
}

/**
 * The phone's client of YoutubePlaylistService's tag sync API (`https://<pc>:<port>/api/v1`, wire format in YPS's
 * `04 API/Endpoints/Tag Sync API.md`) over the pinned [transport].
 */
class YpsSyncApi @Inject constructor(private val transport: PinnedHttps) : TagSyncApi {

    /** `GET /tags/revision`: the cheap change check. */
    override suspend fun revision(endpoint: SyncEndpoint, token: String): ApiResult<RevisionResponse> =
        authorized(token) {
            call(SyncWire::decodeRevision) { transport.exchange(endpoint, "GET", "$BASE/tags/revision", token, null) }
        }

    /**
     * `POST /tags/sync`: sends the phone's lists and gets the merged ones back. A body over 4 MiB of UTF-8 (YPS's
     * request cap) is [ApiResult.Rejected] with 413 before any connection exists.
     */
    override suspend fun sync(endpoint: SyncEndpoint, token: String, request: SyncRequest): ApiResult<SyncResponse> =
        authorized(token) {
            val body = SyncWire.encodeSyncRequest(request)
            if (body.toByteArray(Charsets.UTF_8).size > PinnedHttps.MAX_BODY_BYTES) {
                ApiResult.Rejected(HTTP_PAYLOAD_TOO_LARGE, null)
            } else {
                call(SyncWire::decodeSyncResponse) {
                    transport.exchange(endpoint, "POST", "$BASE/tags/sync", token, body)
                }
            }
        }

    /**
     * `POST /pairing/complete` with the owner's [code] (no token: the code is the credential). A [code] that is not six
     * ASCII digits, or a [deviceName] that breaks YPS's rule (1 to 64 characters, no control character; sent as given),
     * is [ApiResult.Rejected] with 400 before any connection exists.
     */
    override suspend fun completePairing(
        endpoint: SyncEndpoint,
        code: String,
        deviceName: String,
    ): ApiResult<PairingResponse> {
        if (!SyncWire.isValidPairingCode(code) || !SyncWire.isValidDeviceName(deviceName)) {
            return ApiResult.Rejected(HTTP_BAD_REQUEST, null)
        }
        val body = SyncWire.encodePairingRequest(code, deviceName)
        return call(SyncWire::decodePairing) {
            transport.exchange(endpoint, "POST", "$BASE/pairing/complete", null, body)
        }
    }

    private inline fun <T> authorized(token: String, block: () -> ApiResult<T>): ApiResult<T> =
        if (SyncWire.isHeaderSafeToken(token)) block() else ApiResult.Unauthorized

    /** Sends with [send] and maps the answer with [decode]; see [sendGuarded]. */
    private suspend fun <T> call(decode: (String) -> T?, send: suspend () -> HttpExchange): ApiResult<T> =
        sendGuarded(send) { answer -> resultOf(answer, decode) }

    private fun <T> resultOf(answer: HttpExchange, decode: (String) -> T?): ApiResult<T> =
        when (answer.status) {
            in SUCCESS -> decode(answer.body)?.let { ApiResult.Ok(it) } ?: ApiResult.Malformed
            HTTP_UNAUTHORIZED -> ApiResult.Unauthorized
            HTTP_FORBIDDEN -> ApiResult.Forbidden(SyncWire.errorMessage(answer.body))
            HTTP_CONFLICT -> ApiResult.NotSeeded
            HTTP_GONE -> ApiResult.PairingExpired
            HTTP_TOO_MANY_REQUESTS -> ApiResult.RateLimited(retryAfterSeconds(answer.retryAfter))
            in SERVER_ERROR -> ApiResult.ServerError
            else -> ApiResult.Rejected(answer.status, SyncWire.errorMessage(answer.body))
        }

    private companion object {
        const val BASE = "/api/v1"
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_PAYLOAD_TOO_LARGE = 413
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_CONFLICT = 409
        const val HTTP_GONE = 410
        const val HTTP_TOO_MANY_REQUESTS = 429
        val SUCCESS = 200..299
        val SERVER_ERROR = 500..599

        /** `Retry-After` in seconds; the HTTP-date form, a negative or any other value is null. */
        fun retryAfterSeconds(header: String?): Long? = header?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
    }
}

/**
 * Sends with [send] and maps the answer with [map]. The API never throws for a failed call: an [IOException] and any
 * other platform [RuntimeException] that [send] throws (an Android `HttpURLConnection` can throw
 * `IllegalArgumentException` or `SecurityException`) become a result through [failureOf]. A [CancellationException] is
 * rethrown: it is the caller's cancellation. Only [send] is guarded: [map] runs outside the catch, so a decoder bug
 * throws instead of reading as [ApiResult.Unreachable] ("PC not reachable").
 */
@Suppress("TooGenericExceptionCaught") // RuntimeException on purpose: see the KDoc.
internal suspend fun <T> sendGuarded(
    send: suspend () -> HttpExchange,
    map: (HttpExchange) -> ApiResult<T>,
): ApiResult<T> {
    val sent = try {
        Result.success(send())
    } catch (error: CancellationException) {
        throw error
    } catch (error: IOException) {
        Result.failure(error)
    } catch (error: RuntimeException) {
        Result.failure(error)
    }
    return sent.fold(onSuccess = map, onFailure = ::failureOf)
}

/**
 * The [ApiResult] for a send that failed: [error] is the [IOException] or platform [RuntimeException] the exchange
 * threw before a usable HTTP answer (see [sendGuarded]). A certificate refusal anywhere in the cause chain (the
 * [com.rolla.musicplayer.core.sync.net.PinMismatchException], or the trust manager's refusal of an empty chain) is
 * [ApiResult.PinMismatch], however the platform wraps it; every other failure is [ApiResult.Unreachable] with the
 * exception's simple class name, never its message (it can hold the peer's address).
 */
internal fun failureOf(error: Throwable): ApiResult<Nothing> = when {
    error is RefusedAddressException -> ApiResult.RefusedAddress
    causeChain(error).any { it is CertificateException } -> ApiResult.PinMismatch
    else -> ApiResult.Unreachable(error.javaClass.simpleName.ifEmpty { "IOException" })
}

private const val MAX_CAUSE_DEPTH = 16

private fun causeChain(error: Throwable): Sequence<Throwable> =
    generateSequence(error) { it.cause }.take(MAX_CAUSE_DEPTH)
