package com.jayveerraj.spamwall.api

import android.content.Context
import android.content.pm.PackageManager
import com.jayveerraj.spamwall.data.ConnectedApp
import com.jayveerraj.spamwall.data.SpamWallDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import java.security.MessageDigest

/**
 * The apps the user allowed to use SpamWall's API. An approval names a package and the
 * certificates it was signed with at the time, so an app that later takes over the package name
 * (after the approved one was uninstalled) is not trusted.
 */
class Connections(context: Context, private val db: SpamWallDatabase, scope: CoroutineScope) {
    private val packageManager = context.packageManager

    val apps: StateFlow<List<ConnectedApp>?> = db.connectedApps().observeAll().stateIn(scope, SharingStarted.Eagerly, null)

    /** The approval of [packageName], or null if it has none or is no longer signed as when approved. */
    suspend fun approved(packageName: String): ConnectedApp? {
        val app = apps.filterNotNull().first().firstOrNull { it.packageName == packageName } ?: return null
        return app.takeIf { signedAsApproved(it) }
    }

    /** Approves [packageName] as currently signed; false if its certificates can't be read. */
    suspend fun approve(packageName: String, label: String): Boolean {
        val certificates = certificatesOf(packageName)
        if (certificates.isNullOrEmpty()) return false
        db.connectedApps().upsert(ConnectedApp(packageName, label, certificates.joinToString(SEPARATOR)))
        return true
    }

    suspend fun revoke(packageName: String) = db.connectedApps().delete(packageName)

    private fun signedAsApproved(app: ConnectedApp): Boolean {
        val digests = app.certificates.split(SEPARATOR).filter { it.isNotEmpty() }
        return digests.isNotEmpty() && digests.all { hex ->
            // Also true after the app rotated to a new key with proof of the approved one (APK signature v3).
            packageManager.hasSigningCertificate(app.packageName, hex.hexToBytes(), PackageManager.CERT_INPUT_SHA256)
        }
    }

    /** SHA-256 digests (hex) of the certificates [packageName] is currently signed with. */
    private fun certificatesOf(packageName: String): List<String>? = try {
        val info = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        info.signingInfo?.apkContentsSigners?.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).toHex()
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private companion object {
        const val SEPARATOR = ","

        fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

        fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}
