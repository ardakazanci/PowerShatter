package io.github.ardakazanci.powershatter.license

import java.io.InputStream
import java.security.Signature
import java.security.cert.CertPathBuilder
import java.security.cert.CertPathValidator
import java.security.cert.CertStore
import java.security.cert.CertificateFactory
import java.security.cert.CollectionCertStoreParameters
import java.security.cert.PKIXBuilderParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509CertSelector
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.Date
import kotlin.math.abs

/**
 * Checks that a license was signed by JetBrains. The IDE obtains the license and describes it in a
 * "confirmation stamp", whose format is documented in `LicensingFacade.getConfirmationStamp`.
 *
 * Adapted from https://github.com/JetBrains/marketplace-makemecoffee-plugin, Copyright JetBrains s.r.o.,
 * under the Apache License 2.0. See `resources/license/NOTICE.txt`.
 */
class LicenseCheck(roots: InputStream) {
    private val roots = roots.use { certificates.generateCertificates(it) }.map { TrustAnchor(it as X509Certificate, null) }.toSet()

    fun isValid(stamp: String, now: Long = System.currentTimeMillis()): Boolean = try {
        when {
            stamp.startsWith(KEY) -> isKeyValid(stamp.removePrefix(KEY))
            stamp.startsWith(SERVER) -> isServerStampValid(stamp.removePrefix(SERVER), now)
            else -> false
        }
    } catch (_: Exception) {
        false
    }

    /** A license from a JetBrains Account or an activation code. */
    private fun isKeyValid(key: String): Boolean {
        val (id, license, signature, certificate) = key.split("-").also { if (it.size != 4) return false }
        val data = decode(license)
        // The certificate may have expired since then. What matters is that JetBrains signed the license with it.
        return isSigned(data, "SHA1withRSA", decode(signature), trusted(decode(certificate), emptyList(), null)) &&
            "\"licenseId\":\"$id\"" in data.decodeToString()
    }

    /** A license from a company's own license server. */
    private fun isServerStampValid(stamp: String, now: Long): Boolean {
        val parts = stamp.split(":")
        val (expectedMachine, time, machine, algorithm, signature) = parts
        val certificate = trusted(decode(parts[5]), parts.drop(6).map(::decode), Date(now))
        return isSigned("$time:$machine".toByteArray(), algorithm, decode(signature), certificate) &&
            expectedMachine == machine && abs(now - time.toLong()) < SERVER_STAMP_MILLIS
    }

    private fun isSigned(data: ByteArray, algorithm: String, signature: ByteArray, by: X509Certificate): Boolean =
        Signature.getInstance(algorithm).run {
            initVerify(by)
            update(data)
            verify(signature)
        }

    /** Throws an exception unless one of the root certificates vouches for this one. */
    private fun trusted(encoded: ByteArray, intermediates: List<ByteArray>, at: Date?): X509Certificate {
        val certificate = parse(encoded)
        val parameters = PKIXBuilderParameters(roots, X509CertSelector().also { it.certificate = certificate }).apply {
            isRevocationEnabled = false
            date = at ?: certificate.notBefore
            addCertStore(CertStore.getInstance("Collection", CollectionCertStoreParameters(intermediates.map(::parse) + certificate)))
        }
        val path = CertPathBuilder.getInstance("PKIX").build(parameters).certPath
        CertPathValidator.getInstance("PKIX").validate(path, parameters)
        return certificate
    }

    private fun parse(encoded: ByteArray) = certificates.generateCertificate(encoded.inputStream()) as X509Certificate

    private fun decode(text: String): ByteArray = Base64.getMimeDecoder().decode(text)

    private companion object {
        const val KEY = "key:"
        const val SERVER = "stamp:"
        const val SERVER_STAMP_MILLIS = 60 * 60 * 1000L
        val certificates: CertificateFactory get() = CertificateFactory.getInstance("X.509")
    }
}
