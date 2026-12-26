package com.cinemora.app

import java.net.URI
import java.util.Locale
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
            val host = uri.host?.lowercase(Locale.ROOT)
            val approvedHost = provider.rootHost.trim().trimEnd('.').lowercase(Locale.ROOT)
            assertNotNull("URL must contain a valid host for " + provider.id + ": " + provider.url, host)
            assertTrue(
                "URL host '" + host + "' must match approved host '" + approvedHost + "' for " + provider.id + ": " + provider.url,
                host == approvedHost || host!!.endsWith("." + approvedHost)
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
        assertTrue("Missing provider IDs: " + (expected - ids), ids.containsAll(expected))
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
