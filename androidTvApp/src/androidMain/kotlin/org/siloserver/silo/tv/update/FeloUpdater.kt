package org.siloserver.silo.tv.update

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.siloserver.silo.tv.BuildConfig
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class UpdateFileProvider : FileProvider()

private const val RELEASES = "https://api.github.com/repos/signde/silo-android/releases"
private const val CHECK_INTERVAL = 12L * 60 * 60 * 1000

internal class FeloUpdater(private val context: Context) {
    private val prefs = context.getSharedPreferences("felo_updates", Context.MODE_PRIVATE)
    private val downloads = Mutex()
    private val directory = File(context.cacheDir, "felo-updates")
    // Never attach a Silo account's headers, cookies or server configuration to GitHub requests.
    private val client by lazy {
        OkHttpClient.Builder().followSslRedirects(false)
            .callTimeout(3, TimeUnit.MINUTES).build()
    }

    var automatic: Boolean
        get() = prefs.getBoolean("automatic", true)
        set(value) = prefs.edit { putBoolean("automatic", value) }

    private fun request(url: String) = client.newCall(
        Request.Builder().url(url).header("User-Agent", "Felo/${BuildConfig.VERSION_NAME}").build(),
    )

    suspend fun check(): FeloRelease? = withContext(Dispatchers.IO) {
        val call = request(RELEASES)
        call.timeout().timeout(15, TimeUnit.SECONDS)
        call.execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub HTTP ${response.code}")
            val update = findUpdate(response.body!!.string(), BuildConfig.VERSION_NAME, Build.SUPPORTED_ABIS.toList())
            update
        }
    }

    suspend fun onForeground(): FeloRelease? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        directory.listFiles()?.forEach {
            if (it.name != "${BuildConfig.VERSION_CODE}.apk" || now - it.lastModified() > CHECK_INTERVAL) {
                it.delete()
            }
        }
        if (!automatic || now - prefs.getLong("lastCheck", 0L) in 0 until CHECK_INTERVAL) {
            return@withContext null
        }
        // Throttle even when GitHub is unavailable. Manual checks always bypass this.
        prefs.edit { putLong("lastCheck", now) }
        check().takeIf { automatic }
    }

    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun requestPermission(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 26) {
            activity.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
            )
        }
    }

    suspend fun download(release: FeloRelease, progress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        downloads.withLock { downloadApk(release, progress) }
    }

    private suspend fun downloadApk(release: FeloRelease, progress: (Int) -> Unit): File {
        directory.mkdirs()
        val file = File(directory, "${BuildConfig.VERSION_CODE}.apk")
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            request(release.url).execute().use { response ->
                if (!response.isSuccessful) throw IOException("GitHub HTTP ${response.code}")
                val input = response.body!!.byteStream()
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var received = 0
                    var lastPercent = -1
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count == -1) break
                        received += count
                        require(received <= release.size)
                        hash.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        val percent = (received * 100L / release.size).toInt()
                        if (percent != lastPercent) {
                            progress(percent)
                            lastPercent = percent
                        }
                    }
                    require(received == release.size)
                }
            }
            require(hash.digest().joinToString("") { "%02x".format(it) } == release.sha256)
            verifyApk(file, release)
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyApk(file: File, release: FeloRelease) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val installed = pm.getPackageInfo(context.packageName, flags)
        val candidate = requireNotNull(pm.getPackageArchiveInfo(file.path, flags))
        require(candidate.packageName == installed.packageName && candidate.versionName == release.name)
        require(PackageInfoCompat.getLongVersionCode(candidate) > PackageInfoCompat.getLongVersionCode(installed))
        fun signers(info: PackageInfo) = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners?.toSet()
        } else {
            info.signatures?.toSet()
        }
        val trusted = signers(installed)
        require(!trusted.isNullOrEmpty() && trusted == signers(candidate))
    }

    @Suppress("DEPRECATION")
    fun install(activity: Activity, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        // A generic VIEW opens a chooser with archive utilities on some TVs.
        val install = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            activity.startActivity(install)
        } catch (_: ActivityNotFoundException) {
            activity.startActivity(install.setAction(Intent.ACTION_VIEW))
        }
    }
}
