package org.nanokvm.mobile.runtime

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.time.format.DateTimeFormatter
import javax.net.ssl.SSLException
import org.nanokvm.protocol.CertificateInspection

internal fun CertificateInspection.toCertificateDetails(
    reason: CertificatePresentationReason,
): CertificateDetails = CertificateDetails(
    sha256 = fingerprint.colonSeparated(),
    subject = subject,
    issuer = issuer,
    subjectAlternativeNames = subjectAlternativeNames.dnsNames + subjectAlternativeNames.ipAddresses,
    validFrom = DateTimeFormatter.ISO_INSTANT.format(validFrom),
    validUntil = DateTimeFormatter.ISO_INSTANT.format(validUntil),
    reason = reason,
    metadataTruncated = metadataTruncated,
)

/** The initial socket can fail before TLS starts. Never display raw exception messages. */
internal fun Throwable?.toInspectionFailure(): ConnectionFailure {
    val causes = generateSequence(this) { it.cause }.take(12).toList()
    return when {
        causes.any { it is CertificateException || it is SSLException } ->
            ConnectionFailure.CertificateInspectionFailed
        causes.any { it is SocketTimeoutException } -> ConnectionFailure.TimedOut
        causes.any { it is ConnectException || it is UnknownHostException || it is NoRouteToHostException } ->
            ConnectionFailure.Unreachable
        else -> ConnectionFailure.CertificateInspectionFailed
    }
}
