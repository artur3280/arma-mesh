package mesh.tactical.android

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Authorized lab helper. The payload is written only to the target app's private cache,
 * never to logcat or test output, and must be deleted immediately after the pairing run.
 */
@RunWith(AndroidJUnit4::class)
class PairingFixtureInstrumentedTest {
    @Test
    fun createPrivatePairingFixtureWhenExplicitlyEnabled() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        require(InstrumentationRegistry.getArguments().getString("allowQrFixture") == "true")
        val context = instrumentation.targetContext
        val callsign = context.getSharedPreferences(UI_PREFS_NAME, 0).getString("callsign", null)
        require(!callsign.isNullOrBlank())

        val runtime = MeshRuntime(context, callsign)
        try {
            val fixture = File(context.cacheDir, "pairing-qa.txt")
            fixture.writeText(runtime.requestOwnPairingPayload(), Charsets.UTF_8)
            assertTrue(fixture.isFile && fixture.length() in 80..240)
        } finally {
            runtime.stop()
        }
    }
}
