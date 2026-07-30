package com.anhvu.loanpay.featurekit.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingDestinationStoreTest {
    @Test
    fun `a destination is consumed exactly once`() {
        val store = PendingDestinationStore()
        store.set("loans/42")

        assertEquals("loans/42", store.consume())
        // The second consumer gets nothing — auth success cannot re-fire an
        // already-honored deep link.
        assertNull(store.consume())
    }

    @Test
    fun `consume with nothing pending is null`() {
        assertNull(PendingDestinationStore().consume())
    }

    @Test
    fun `a newer destination replaces the old one`() {
        val store = PendingDestinationStore()
        store.set("loans/1")
        store.set("payment/2")

        assertEquals("payment/2", store.consume())
        assertNull(store.consume())
    }
}
