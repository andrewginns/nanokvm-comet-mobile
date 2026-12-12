package org.nanokvm.mobile.runtime

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Test

class InspectionFailureTest {
    @Test
    fun socketFailuresAreDistinctFromTlsProblems() {
        listOf(ConnectException(), UnknownHostException(), NoRouteToHostException()).forEach { cause ->
            assertEquals(ConnectionFailure.Unreachable, IOException(cause).toInspectionFailure())
        }
        assertEquals(ConnectionFailure.TimedOut, SocketTimeoutException().toInspectionFailure())
        listOf(
            null,
            IOException(),
            CertificateException(),
            SSLHandshakeException("test").apply { initCause(ConnectException()) },
        ).forEach { cause ->
            assertEquals(ConnectionFailure.CertificateInspectionFailed, cause.toInspectionFailure())
        }
    }
}
