package io.github.ardakazanci.powershatter.license

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uses licenses signed by an authority that was made up for this test. Its private keys weren't kept. */
class LicenseCheckTest {
    private fun resource(name: String) = javaClass.getResourceAsStream("/license/$name")!!
    private val check = LicenseCheck(resource("test-root.pem"))
    private val key: String
    private val serverStamp: String

    init {
        val (first, second) = resource("test-licenses.txt").bufferedReader().readLines()
        key = first
        serverStamp = second
    }

    @Test
    fun `accepts licenses signed by the authority`() {
        assertTrue(check.isValid(key))
        assertTrue(check.isValid(serverStamp, SIGNED_AT))
    }

    @Test
    fun `accepts only JetBrains outside this test`() {
        val real = LicenseCheck(resource("jetbrains-roots.pem"))
        assertFalse(real.isValid(key))
        assertFalse(real.isValid(serverStamp, SIGNED_AT))
    }

    @Test
    fun `rejects licenses that were changed`() {
        assertFalse(check.isValid(key.replace("TESTID", "OTHERID")))
        val (id, license, signature, certificate) = key.split("-")
        val other = java.util.Base64.getEncoder().encodeToString("""{"licenseId":"TESTID","products":["x"]}""".toByteArray())
        assertTrue(check.isValid(listOf(id, license, signature, certificate).joinToString("-")))
        assertFalse(check.isValid(listOf(id, other, signature, certificate).joinToString("-")))
        assertFalse(check.isValid(serverStamp.replace("$SIGNED_AT", "${SIGNED_AT + 1}"), SIGNED_AT))
    }

    @Test
    fun `rejects old answers and answers for another machine`() {
        val hour = 60 * 60 * 1000L
        assertTrue(check.isValid(serverStamp, SIGNED_AT + hour - 1))
        assertFalse(check.isValid(serverStamp, SIGNED_AT + hour))
        assertFalse(check.isValid(serverStamp.replaceFirst("machine", "another"), SIGNED_AT))
    }

    @Test
    fun `rejects anything it can't read`() {
        for (stamp in listOf("", "key:", "key:a-b-c-d", "stamp:", "stamp:a:b:c:d:e:f", "eval:1800000000000")) {
            assertFalse(stamp, check.isValid(stamp))
        }
    }

    private companion object {
        const val SIGNED_AT = 1_800_000_000_000
    }
}
