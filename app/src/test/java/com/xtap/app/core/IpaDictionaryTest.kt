package com.xtap.app.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Reads the real assets/ipa_en.tgz (built by tools/build_ipa.py from
 * CMUdict): sample words resolve, unknown words do not, stress marks survive.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IpaDictionaryTest {

    private val dict = IpaDictionary(ApplicationProvider.getApplicationContext<Application>())

    @Test fun sampleWordsResolve() = runBlocking {
        assertNotNull(dict.lookup("ubiquitous"))
        assertNotNull(dict.lookup("hello"))
        assertNotNull(dict.lookup("good morning"))
    }

    @Test fun unknownWordIsNull() = runBlocking {
        assertNull(dict.lookup("xyzzyq"))
    }

    @Test fun stressMarkIsKept() = runBlocking {
        val ipa = dict.lookup("ubiquitous")
        assertNotNull(ipa)
        assertTrue("IPA should carry a stress mark: $ipa", ipa!!.contains('ˈ'))
    }
}