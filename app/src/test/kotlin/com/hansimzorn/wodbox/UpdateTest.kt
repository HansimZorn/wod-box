package com.hansimzorn.wodbox

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSigningInfo
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.security.MessageDigest

/** Update-Prüfung gegen einen echten lokalen Webserver, der die GitHub-Releases nachstellt. */
@RunWith(RobolectricTestRunner::class)
class UpdateTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val packages = shadowOf(context.packageManager)
    private val files = mutableMapOf<String, ByteArray>()
    private lateinit var server: HttpServer
    private lateinit var updater: Updater

    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val mine = Signature("aa11")
    private val foreign = Signature("bb22")
    private val info = UpdateInfo(10200, "1.2.0", sha256(apk), "Timer verbessert")

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun packageInfo(name: String, code: Long, signature: Signature) = PackageInfo().apply {
        packageName = name
        longVersionCode = code
        signingInfo = Shadow.newInstanceOf(SigningInfo::class.java).also {
            Shadow.extract<ShadowSigningInfo>(it).setSignatures(arrayOf(signature))
        }
    }

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
        server.createContext("/") { exchange ->
            val body = files[exchange.requestURI.path]
            exchange.sendResponseHeaders(if (body == null) 404 else 200, body?.size?.toLong() ?: -1)
            exchange.responseBody.use { if (body != null) it.write(body) }
        }
        server.start()
        updater = Updater(context, "http://localhost:${server.address.port}")
        packages.installPackage(packageInfo(context.packageName, 10100, mine))
    }

    @After
    fun stop() = server.stop(0)

    private fun publish(json: String) {
        files["/latest/download/update.json"] = json.toByteArray()
    }

    private fun publish(info: UpdateInfo, apk: ByteArray = this.apk) {
        publish("""{"versionCode":${info.versionCode},"versionName":"${info.versionName}","sha256":"${info.sha256}","changes":"${info.changes}"}""")
        files["/download/v${info.versionName}/wod-box-${info.versionName}.apk"] = apk
    }

    private fun downloaded(name: String = context.packageName, code: Long = 10200, signature: Signature = mine) =
        packages.setPackageArchiveInfo(updater.file.path, packageInfo(name, code, signature))

    private fun assertRejected(reason: String) {
        try {
            updater.download(info) {}
            fail("Hätte abgelehnt werden müssen")
        } catch (e: UpdateException) {
            assertTrue("${e.message}", reason in e.message!!)
        }
        assertFalse("Abgelehnte Datei muss gelöscht sein", updater.file.exists())
    }

    @Test
    fun `hoehere Version wird mit Aenderungen gemeldet`() {
        publish(info)
        assertEquals(info, updater.check())
    }

    @Test
    fun `gleiche oder aeltere Version und fehlendes Release melden nichts`() {
        assertNull(updater.check())
        publish(info.copy(versionCode = 10100))
        assertNull(updater.check())
        publish(info.copy(versionCode = 1))
        assertNull(updater.check())
    }

    @Test
    fun `ohne Netz gibt es einen gewoehnlichen Lesefehler`() {
        server.stop(0)
        try {
            updater.check()
            fail()
        } catch (_: IOException) {
        }
    }

    @Test
    fun `unsinnige update json wird wie ein Lesefehler behandelt`() {
        for (bad in listOf(
            "kaputt", "{}",
            """{"versionCode":10200,"versionName":"../../boese","sha256":"${info.sha256}","changes":""}""",
            """{"versionCode":10200,"versionName":"1.2.0","sha256":"abc","changes":""}""",
        )) {
            publish(bad)
            try {
                updater.check()
                fail(bad)
            } catch (_: IOException) {
            }
        }
    }

    @Test
    fun `richtige Datei wird geladen und geprueft`() {
        publish(info)
        downloaded()
        val progress = mutableListOf<Int>()
        val file = updater.download(info) { progress += it }
        assertTrue(file.readBytes().contentEquals(apk))
        assertEquals(100, progress.last())
        assertEquals(progress.sorted(), progress)
    }

    // Abnahme

    @Test
    fun `falsche Pruefsumme wird abgelehnt`() {
        publish(info, apk = apk.copyOf().also { it[5] = 0 })
        downloaded()
        assertRejected("Prüfsumme")
    }

    @Test
    fun `fremde Signatur wird abgelehnt`() {
        publish(info)
        downloaded(signature = foreign)
        assertRejected("Signatur")
    }

    @Test
    fun `fremder Paketname wird abgelehnt`() {
        publish(info)
        downloaded(name = "com.example.boese")
        assertRejected("nicht die WOD Box")
    }

    @Test
    fun `Datei mit anderer Version als angekuendigt wird abgelehnt`() {
        publish(info)
        downloaded(code = 10100)
        assertRejected("Version")
    }

    @Test
    fun `unlesbare APK wird abgelehnt`() {
        publish(info)
        assertRejected("nicht die WOD Box")
    }

    @Test
    fun `hoechstens einmal taeglich`() {
        val now = 1_800_000_000_000
        assertTrue(isUpdateCheckDue(lastCheck = null, now))
        assertFalse(isUpdateCheckDue(now - 23 * 3_600_000, now))
        assertTrue(isUpdateCheckDue(now - 24 * 3_600_000, now))
        assertTrue("Uhr wurde zurückgestellt", isUpdateCheckDue(now + 3_600_000, now))
    }

    @Test
    fun `alte Downloads werden aufgeraeumt`() {
        File(updater.file.path).apply { parentFile!!.mkdirs() }.writeText("alt")
        updater.cleanUp()
        assertFalse(updater.file.exists())
    }
}
