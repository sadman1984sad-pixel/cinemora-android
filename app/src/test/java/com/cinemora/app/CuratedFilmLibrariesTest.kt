package com.cinemora.app

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CuratedFilmLibrariesTest {
    @Test
    fun providerIdsAreUniqueAndAllDestinationsUseHttps() {
        val ids = curatedFilmLibraries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        curatedFilmLibraries.forEach { provider ->
            val uri = URI(provider.url)
            assertEquals("https", uri.scheme)
            assertNotNull(uri.host)
            assertTrue(
                "URL host must match its approved provider host for \${provider.id}",
                uri.host == provider.rootHost || uri.host.endsWith(".\${provider.rootHost}")
            )
        }
    }

    @Test
    fun expandedGlobalDirectoryContainsTheRequestedProviderGroups() {
        val ids = curatedFilmLibraries.map { it.id }.toSet()
        val expected = setOf(
            "passionflix", "dekkoo", "elsecinema", "erikalust", "xconfessions",
            "xillimite", "fourchambers", "fanza", "aebn", "nakedsword",
            "gagaafterdark", "vixenplus", "hardwerk", "kink", "lustery",
            "makelovenotporn", "beautifulagony", "sexschool", "crashpad",
            "queerporn", "dorceltv", "onlyfans"
        )
        assertTrue("Missing provider IDs: \${expected - ids}", ids.containsAll(expected))
    }

    @Test
    fun shortFormAndCreatorPlatformsAreNotMarkedAsFeatureFilmLibraries() {
        val shortFormIds = setOf(
            "xconfessions", "lustery", "makelovenotporn", "beautifulagony",
            "sexschool", "crashpad", "queerporn", "onlyfans", "dorceltv", "txxx"
        )
        shortFormIds.forEach { id ->
            val provider = curatedFilmLibraries.firstOrNull { it.id == id }
            assertNotNull("Missing short-form provider $id", provider)
            assertFalse("$id must not be indexed as a feature-film source", provider!!.hasFeatureFilms)
        }
    }

    @Test
    fun explicitProvidersAreMarkedForAgeGate() {
        val explicitIds = setOf(
            "redemption", "pinkeiga", "lust", "pinklabel", "dorcel",
            "adulttime", "sssh", "elsecinema", "erikalust", "xconfessions",
            "xillimite", "fourchambers", "fanza", "aebn", "nakedsword",
            "gagaafterdark", "vixenplus", "hardwerk", "kink", "lustery",
            "makelovenotporn", "beautifulagony", "sexschool", "crashpad",
            "queerporn", "onlyfans", "dorceltv", "txxx"
        )
        val marked = curatedFilmLibraries.filter { it.is18Plus }.map { it.id }.toSet()
        assertTrue("Explicit provider is missing the age gate", marked.containsAll(explicitIds))
    }
}
