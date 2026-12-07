package com.kirana.fefoguard.domain.engine

/**
 * A UPI address ("name@bank"). The payment QR carries it literally, so only characters that cannot break the
 * link are accepted. Kept here so the form and the repository can never disagree about what is valid.
 */
object UpiAddress {
    private val pattern = Regex("[A-Za-z0-9._-]+@[A-Za-z0-9._-]+")

    fun isValid(address: String): Boolean = pattern.matches(address)
}
