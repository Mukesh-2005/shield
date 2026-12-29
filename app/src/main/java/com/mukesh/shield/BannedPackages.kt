package com.mukesh.shield

/**
 * Apps that must always be suspended if ever installed, full stop - no time limit, no schedule,
 * just never usable. For apps distributed through Play Store (so the unknown-sources
 * restriction doesn't apply to them), since Play Store itself can't be blocked wholesale.
 *
 * Tor Browser specifically bypasses DNS-based content filtering entirely - it does its own
 * routing inside the Tor network, ignoring the system's configured DNS resolver completely.
 */
object BannedPackages {
    val PACKAGES = setOf(
        "org.torproject.torbrowser",
    )
}
