package com.example

import com.example.data.remote.ApkSigningInspector
import com.example.data.remote.GoogleAuthResult
import com.example.data.remote.REGISTERED_OAUTH_SHA1
import com.google.android.gms.common.api.CommonStatusCodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCalendarAndAuthTest {

    @Test
    fun `code 8 with mismatched signing SHA1 returns SigningMismatch diagnostic`() {
        val actual = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD"
        val result = ApkSigningInspector.diagnoseApiError(
            statusCode = CommonStatusCodes.INTERNAL_ERROR,
            actualSha1 = actual,
            expectedSha1 = REGISTERED_OAUTH_SHA1
        )
        assertTrue(result is GoogleAuthResult.SigningMismatch)
        val mismatch = result as GoogleAuthResult.SigningMismatch
        assertEquals(8, mismatch.statusCode)
        assertEquals(actual, mismatch.actualSha1)
        assertEquals(REGISTERED_OAUTH_SHA1, mismatch.expectedSha1)
    }

    @Test
    fun `code 10 with mismatched signing SHA1 returns SigningMismatch diagnostic`() {
        val actual = "11:22:33:44:55:66:77:88:99:00:AA:BB:CC:DD:EE:FF:11:22:33:44"
        val result = ApkSigningInspector.diagnoseApiError(
            statusCode = CommonStatusCodes.DEVELOPER_ERROR,
            actualSha1 = actual,
            expectedSha1 = REGISTERED_OAUTH_SHA1
        )
        assertTrue(result is GoogleAuthResult.SigningMismatch)
        assertEquals(10, (result as GoogleAuthResult.SigningMismatch).statusCode)
    }

    @Test
    fun `code 8 with matching SHA1 returns actionable OAuth Test User guidance`() {
        val result = ApkSigningInspector.diagnoseApiError(
            statusCode = CommonStatusCodes.INTERNAL_ERROR,
            actualSha1 = REGISTERED_OAUTH_SHA1.lowercase(),
            expectedSha1 = REGISTERED_OAUTH_SHA1
        )
        assertTrue(result is GoogleAuthResult.Error)
        assertTrue((result as GoogleAuthResult.Error).message.contains("Test User"))
    }

    @Test
    fun `canceled status returns clean cancellation message`() {
        val result = ApkSigningInspector.diagnoseApiError(
            statusCode = CommonStatusCodes.CANCELED,
            actualSha1 = "AA:BB:CC",
            expectedSha1 = REGISTERED_OAUTH_SHA1
        )
        assertTrue(result is GoogleAuthResult.Error)
        assertTrue((result as GoogleAuthResult.Error).message.contains("cancelled", ignoreCase = true))
    }
}
