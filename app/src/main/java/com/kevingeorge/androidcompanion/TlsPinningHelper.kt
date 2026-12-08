package com.kevingeorge.androidcompanion

import android.annotation.SuppressLint
import android.util.Base64
import okhttp3.OkHttpClient
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.X509TrustManager

/**
 * Configures Trust-On-First-Use (TOFU) SHA-256 certificate pinning for `wss://`
 * connections to `windows-companion` on local Wi-Fi networks.
 * Author: kevingeorge
 */
object TlsPinningHelper {

    fun buildOkHttpClient(
        useTls: Boolean,
        expectedPinSha256: String,
        onTofuPinCaptured: (String) -> Unit
    ): OkHttpClient {
        val baseBuilder = OkHttpClient.Builder()
            .pingInterval(30, TimeUnit.SECONDS)

        if (!useTls) {
            return baseBuilder.build()
        }

        val trustManager = TofuTrustManager(expectedPinSha256, onTofuPinCaptured)
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustManager), SecureRandom())
        }

        return baseBuilder
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            // LAN IPs/self-signed certs are verified by SHA-256 certificate pin rather than public CA SANs.
            .hostnameVerifier(HostnameVerifier { _, _ -> true })
            .build()
    }

    fun computeCertPinSha256(certificate: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
        return "sha256/${Base64.encodeToString(digest, Base64.NO_WRAP)}"
    }

    @SuppressLint("CustomX509TrustManager")
    private class TofuTrustManager(
        private val expectedPinSha256: String,
        private val onTofuPinCaptured: (String) -> Unit
    ) : X509TrustManager {

        @SuppressLint("TrustAllX509TrustManager")
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            val leaf = chain?.firstOrNull()
                ?: throw SSLPeerUnverifiedException("Empty server certificate chain")
            val actualPin = computeCertPinSha256(leaf)
            if (expectedPinSha256.isNotBlank()) {
                if (!actualPin.equals(expectedPinSha256, ignoreCase = false)) {
                    throw SSLPeerUnverifiedException(
                        "TLS certificate pin mismatch! Expected $expectedPinSha256 but got $actualPin"
                    )
                }
            } else {
                onTofuPinCaptured(actualPin)
            }
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
