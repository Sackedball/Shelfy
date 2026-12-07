package com.kirana.fefoguard.domain.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiAddressTest {
    @Test
    fun acceptsOrdinaryAddresses() {
        assertTrue(UpiAddress.isValid("shop@okbank"))
        assertTrue(UpiAddress.isValid("9876543210@ybl"))
        assertTrue(UpiAddress.isValid("ram.kirana-store_1@paytm"))
    }

    @Test
    fun rejectsAddressesThatWouldBreakThePaymentLink() {
        assertFalse(UpiAddress.isValid("shop@"))
        assertFalse(UpiAddress.isValid("@bank"))
        assertFalse(UpiAddress.isValid("shop"))
        assertFalse(UpiAddress.isValid("a b@bank"))
        assertFalse(UpiAddress.isValid("a#b@bank"))
        assertFalse(UpiAddress.isValid("shop@bank&am=1"))
        assertFalse(UpiAddress.isValid("a@@bank"))
    }
}
