package com.joker.netgate.portal

import android.net.Network
import com.joker.netgate.monitor.NetworkMetadataExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * OkHttp-based read-only captive portal probe client.
 *
 * When a target Wi-Fi [Network] is supplied, the client binds both sockets and DNS lookups
 * directly to that network so mobile data cannot mask a captive portal redirect.
 */
class OkHttpPortalProbeClient(
    private val connectTimeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val readTimeoutMs: Long = DEFAULT_TIMEOUT_MS,
) : PortalProbeClient {

    override suspend fun probe(endpointUrl: String, network: Network?): PortalProbeResult =
        withContext(Dispatchers.IO) {
            val client = buildClientForNetwork(network)
            val request = Request.Builder()
                .url(endpointUrl)
                .get()
                .header("Cache-Control", "no-cache")
                .header("Connection", "close")
                .build()

            val startedAt = System.currentTimeMillis()
            try {
                client.newCall(request).execute().use { response ->
                    val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                    val code = response.code
                    when {
                        code == HTTP_NO_CONTENT -> PortalProbeResult.OpenInternet(
                            httpCode = code,
                            endpointUrl = endpointUrl,
                            latencyMs = elapsed,
                        )
                        code in 300..399 -> {
                            val rawLocation = response.header("Location")?.trim()
                            PortalProbeResult.PortalIntercepted(
                                httpCode = code,
                                portalUrl = rawLocation?.takeIf(String::isNotBlank),
                                endpointUrl = endpointUrl,
                                latencyMs = elapsed,
                            )
                        }
                        code == HTTP_OK -> {
                            val body = readBoundedBody(response.body?.string())
                            if (body.isBlank()) {
                                PortalProbeResult.OpenInternet(
                                    httpCode = code,
                                    endpointUrl = endpointUrl,
                                    latencyMs = elapsed,
                                )
                            } else {
                                val extractedUrl = NetworkMetadataExtractor.extractRedirectUrlFromHtml(body)
                                PortalProbeResult.PortalIntercepted(
                                    httpCode = code,
                                    portalUrl = extractedUrl ?: response.request.url.toString(),
                                    endpointUrl = endpointUrl,
                                    bodySnippet = body.take(MAX_SNIPPET_CHARS),
                                    latencyMs = elapsed,
                                )
                            }
                        }
                        else -> PortalProbeResult.ProbeFailure(
                            reason = ProbeFailureReason.IO_ERROR,
                            message = "HTTP $code",
                            endpointUrl = endpointUrl,
                        )
                    }
                }
            } catch (e: SocketTimeoutException) {
                PortalProbeResult.ProbeFailure(
                    reason = ProbeFailureReason.TIMEOUT,
                    message = e.message,
                    endpointUrl = endpointUrl,
                )
            } catch (e: UnknownHostException) {
                PortalProbeResult.ProbeFailure(
                    reason = ProbeFailureReason.DNS_ERROR,
                    message = e.message,
                    endpointUrl = endpointUrl,
                )
            } catch (e: ConnectException) {
                PortalProbeResult.ProbeFailure(
                    reason = ProbeFailureReason.UNREACHABLE,
                    message = e.message,
                    endpointUrl = endpointUrl,
                )
            } catch (e: NoRouteToHostException) {
                PortalProbeResult.ProbeFailure(
                    reason = ProbeFailureReason.UNREACHABLE,
                    message = e.message,
                    endpointUrl = endpointUrl,
                )
            } catch (e: SSLException) {
                PortalProbeResult.ProbeFailure(
                    reason = ProbeFailureReason.SSL_ERROR,
                    message = e.message,
                    endpointUrl = endpointUrl,
                )
            } catch (e: IOException) {
                PortalProbeResult.ProbeFailure(
                    reason = ProbeFailureReason.IO_ERROR,
                    message = e.message,
                    endpointUrl = endpointUrl,
                )
            }
        }

    private fun buildClientForNetwork(network: Network?): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(connectTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)

        if (network != null) {
            builder.socketFactory(network.socketFactory)
            builder.dns(
                object : Dns {
                    override fun lookup(hostname: String) = network.getAllByName(hostname).toList()
                },
            )
        }
        return builder.build()
    }

    private fun readBoundedBody(body: String?): String {
        if (body.isNullOrEmpty()) return ""
        return body.take(MAX_BODY_INSPECT_CHARS)
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 4_000L
        private const val HTTP_OK = 200
        private const val HTTP_NO_CONTENT = 204
        private const val MAX_BODY_INSPECT_CHARS = 8_192
        private const val MAX_SNIPPET_CHARS = 512
    }
}
