package com.neoplayer.app

import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs in the forked Test JVM, not Gradle's JVM. Robolectric suites then exercise this SDK offline. */
class CiEnvironmentTest {
    @Test fun `CI forwards the verified offline SDK directory to the test worker`() {
        assumeTrue("CI-only environment contract", System.getenv("GITHUB_ACTIONS") == "true")
        val directory = System.getenv("ROBOLECTRIC_DEPS_DIR")
        assertFalse("CI must prefetch the Robolectric SDK", directory.isNullOrBlank())
        assertEquals(directory, System.getProperty("robolectric.dependency.dir"))
        assertEquals("true", System.getProperty("robolectric.offline"))
        val jar = File(directory!!, "android-all-instrumented-16-robolectric-13921718-i7.jar")
        assertTrue("The pinned SDK jar must exist in the test worker", jar.isFile && jar.length() > 0L)
    }
}
