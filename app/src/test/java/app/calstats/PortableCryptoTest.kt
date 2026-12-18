package app.calstats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortableCryptoTest {
    @Test fun roundTripAndWrongPassword() {
        val plain = """{"prefs":{"bank_cards":{"cards":"50 000"},"account":{"email":"a@b.ru","phone":"+7 999 000-00-00"}},"work":{"tasks":3}}"""
        val envelope = PortableCrypto.seal(plain, "correct horse battery")
        assertEquals(plain, PortableCrypto.open(envelope, "correct horse battery"))
        assertNull(PortableCrypto.open(envelope, "wrong password"))
        assertNull(PortableCrypto.open("не JSON", "correct horse battery"))
        assertTrue(envelope.contains("\"iter\""))
        assertTrue(!envelope.contains("bank_cards"))
    }
}
