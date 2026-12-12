package com.xtap.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SettingsRepositoryTest {

    private fun newDataStore(tempFolder: File): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { File(tempFolder, "preferences.preferences_pb") }

    @Test
    fun `default settings`() = runTest {
        val temp = createTempDir()
        val repo = SettingsRepository(newDataStore(temp))
        val settings = repo.settingsFlow.first()
        assertEquals("Device Text Recognition", settings.ocrEngine)
        assertEquals("Google Translate", settings.translationEngine)
        assertEquals("English", settings.sourceLanguage)
        assertEquals("Vietnamese", settings.targetLanguage)
        assertEquals(listOf("English"), settings.recentSource)
        assertEquals(52, settings.iconSize)
        assertEquals(236, settings.bgTrans)
        assertTrue(settings.bgStroke)
        assertEquals("Roboto-Medium", settings.font)
        assertEquals(3, settings.textStyle)
    }

    @Test
    fun `setSourceLanguage updates recent list`() = runTest {
        val temp = createTempDir()
        val repo = SettingsRepository(newDataStore(temp))
        repo.setSourceLanguage("Vietnamese")
        val settings = repo.settingsFlow.first()
        assertEquals("Vietnamese", settings.sourceLanguage)
        assertEquals(listOf("Vietnamese", "English"), settings.recentSource)

        repo.setSourceLanguage("French")
        val s2 = repo.settingsFlow.first()
        assertEquals("French", s2.sourceLanguage)
        assertEquals(listOf("French", "Vietnamese", "English"), s2.recentSource)
    }

    @Test
    fun `setTargetLanguage updates recent list`() = runTest {
        val temp = createTempDir()
        val repo = SettingsRepository(newDataStore(temp))
        repo.setTargetLanguage("Japanese")
        val settings = repo.settingsFlow.first()
        assertEquals("Japanese", settings.targetLanguage)
        assertTrue(settings.recentTarget.contains("Japanese"))
    }

    @Test
    fun `setOnboarded persists`() = runTest {
        val temp = createTempDir()
        val repo = SettingsRepository(newDataStore(temp))
        repo.setOnboarded(true)
        assertTrue(repo.settingsFlow.first().onboarded)
    }

    @Test
    fun `update generic key`() = runTest {
        val temp = createTempDir()
        val repo = SettingsRepository(newDataStore(temp))
        repo.update { it[SettingsRepository.THEME] = "dark" }
        assertEquals("dark", repo.settingsFlow.first().theme)
    }
}