package com.anhvu.loanpay.data.security

import android.os.Build
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Best-effort root detection: su binaries on known paths, test-keys build
 * tags, writable system directories. Hand-rolled on purpose — a third-party
 * "attestation" SDK would obscure exactly the reasoning this repo exists to
 * teach, and best-effort is all any CLIENT-side check can honestly claim.
 *
 * FINTECH: DETECT-AND-SIGNAL, never hard-block. A rooted device might be a
 * security researcher, a power user, or an attacker — the client cannot tell.
 * Blocking punishes the first two and barely slows the third (root can hide
 * from root checks). The honest play: tell the user their device weakens the
 * app's guarantees, report the risk TYPE to analytics so fraud models can
 * weigh it server-side, and keep working.
 * // VS-IOS: byte-for-byte the same philosophy as the twin's jailbreak
 * detection (Cydia paths, sandbox write probes) — both are weather reports,
 * not locks.
 */
@Singleton
class RootDetector(
    private val fileExists: (String) -> Boolean,
    private val pathWritable: (String) -> Boolean,
    private val buildTags: () -> String?,
) {
    @Inject
    constructor() : this(
        fileExists = { path -> File(path).exists() },
        pathWritable = { path -> File(path).canWrite() },
        buildTags = { Build.TAGS },
    )

    /** The first signal found, or null on a healthy device. Type only — no paths. */
    fun detect(): String? =
        when {
            SU_PATHS.any(fileExists) -> "su-binary"
            buildTags()?.contains("test-keys") == true -> "test-keys"
            SYSTEM_DIRS.any(pathWritable) -> "writable-system"
            else -> null
        }

    private companion object {
        val SU_PATHS =
            listOf(
                "/system/bin/su",
                "/system/xbin/su",
                "/sbin/su",
                "/system/su",
                "/vendor/bin/su",
                "/su/bin/su",
                "/data/local/bin/su",
                "/data/local/xbin/su",
            )
        val SYSTEM_DIRS = listOf("/system", "/system/bin", "/vendor/bin")
    }
}
