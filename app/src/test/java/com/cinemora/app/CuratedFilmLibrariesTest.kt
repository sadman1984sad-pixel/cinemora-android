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
            "mubi", "netflix", "filmdoo", "lesflicks", "peccadillo", "outtv",
            "heretv", "revry", "vivamax", "duga", "gagaoolala", "globoplay", "unext",
            "makelovenotporn", "beautifulagony", "sexschool", "crashpad",
            "queerporn", "dorceltv", "onlyfans"
        )
        assertTrue("Missing provider IDs: " + (expected - ids), ids.containsAll(expected))
    }

    @Test
    fun shortFormAndCreatorPlatformsAreNotMarkedAsFeatureFilmLibraries() {
        val shortFormIds = setOf(
            "xconfessions", "lustery", "makelovenotporn", "beautifulagony",
            "sexschool", "crashpad", "queerporn", "onlyfans", "dorceltv", "txxx", "vixenplus"
        )
        shortFormIds.forEach { id ->
            val provider = curatedFilmLibraries.firstOrNull { it.id == id }
            assertNotNull("Missing short-form provider $id", provider)
            assertFalse("$id must not be indexed as a feature-film source", provider!!.hasFeatureFilms)
        }
    }

    @Test
    fun allRequestedFilmClassificationFiltersAreAvailable() {
        assertEquals(
            listOf(
                "الكل",
                "رومانسي ودرامي",
                "رومانسي ناضج غير صريح",
                "إيروتيكي قصصي",
                "رعب إيروتيكي",
                "إثارة وجريمة ناضجة",
                "صريح +18",
                "أفلام قصيرة ومقاطع للبالغين"
            ),
            curatedFilmCategoryOptions
        )
        assertTrue("Romantic category should include Passionflix",
            "رومانسي ودرامي" in filmCategoriesFor(curatedFilmLibraries.first { it.id == "passionflix" }))
        assertTrue("Erotic narrative category should include Lust Cinema",
            "إيروتيكي قصصي" in filmCategoriesFor(curatedFilmLibraries.first { it.id == "lust" }))
        assertTrue("Erotic horror category should include Pink Eiga",
            "رعب إيروتيكي" in filmCategoriesFor(curatedFilmLibraries.first { it.id == "pinkeiga" }))
        assertTrue("Mature crime/thriller category should include Tubi",
            "إثارة وجريمة ناضجة" in filmCategoriesFor(curatedFilmLibraries.first { it.id == "tubi" }))
        assertTrue("Brazilian Globoplay should be in the romantic/drama category",
            "رومانسي ودرامي" in filmCategoriesFor(curatedFilmLibraries.first { it.id == "globoplay" }))
        assertFalse("Main GagaOOLala catalogue should not be hidden as fully explicit",
            curatedFilmLibraries.first { it.id == "gagaoolala" }.is18Plus)
        assertFalse("U-NEXT is a general service with selected R-rated titles, not an adult-only provider",
            curatedFilmLibraries.first { it.id == "unext" }.is18Plus)
    }

    @Test
    fun adultCategoriesRemainMarkedAsAdultAndSeparateShortForm() {
        val featureAdult = curatedFilmLibraries.first { it.id == "dorcel" }
        val shortAdult = curatedFilmLibraries.first { it.id == "xconfessions" }
        val scenePlatform = curatedFilmLibraries.first { it.id == "vixenplus" }
        assertTrue("صريح +18" in filmCategoriesFor(featureAdult))
        assertTrue("أفلام قصيرة ومقاطع للبالغين" in filmCategoriesFor(shortAdult))
        assertFalse("Scene-focused Vixen Plus must not be a feature-film library", scenePlatform.hasFeatureFilms)
        assertTrue("أفلام قصيرة ومقاطع للبالغين" in filmCategoriesFor(scenePlatform))
        assertFalse("صريح +18" in filmCategoriesFor(curatedFilmLibraries.first { it.id == "passionflix" }))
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
