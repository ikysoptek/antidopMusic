package com.antidop.music.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FontsourceParserTest {

    @Test
    fun parseList_handlesExtraUnknownFieldsAndMalformedEntriesGracefully() {
        val raw = """
            [
              {
                "id": "poppins",
                "family": "Poppins",
                "subsets": ["devanagari", "latin", "latin-ext"],
                "weights": [400, 500, 700],
                "styles": ["normal", "italic"],
                "defSubset": "latin",
                "variable": false,
                "lastModified": "2024-06-15",
                "category": "sans-serif",
                "license": "OFL-1.1",
                "type": "google",
                "extraUnknownField": {"nested": 123}
              },
              {
                "id": "broken-missing-family",
                "category": "serif"
              },
              {
                "id": "inter",
                "family": "Inter",
                "variable": true
              }
            ]
        """.trimIndent()

        val items = FontsourceParser.parseList(raw)
        assertEquals(2, items.size)

        val poppins = items[0]
        assertEquals("poppins", poppins.id)
        assertEquals("Poppins", poppins.family)
        assertEquals(listOf(400, 500, 700), poppins.weights)
        assertEquals("OFL-1.1", poppins.license)
        assertFalse(poppins.variable)

        val inter = items[1]
        assertEquals("inter", inter.id)
        assertEquals("Inter", inter.family)
        assertEquals("latin", inter.defSubset) // default preserved when omitted
        assertTrue(inter.variable)
    }

    @Test
    fun parseList_corruptJson_returnsEmptyListWithoutCrashing() {
        assertTrue(FontsourceParser.parseList("").isEmpty())
        assertTrue(FontsourceParser.parseList("{not-valid-json").isEmpty())
        assertTrue(FontsourceParser.parseList("<html>502 Bad Gateway</html>").isEmpty())
    }

    @Test
    fun parseDetail_parsesVariantsAndIgnoresMissingAuthorAndExtraFields() {
        val raw = """
            {
              "id": "plus-jakarta-sans",
              "family": "Plus Jakarta Sans",
              "subsets": ["cyrillic-ext", "latin", "latin-ext", "vietnamese"],
              "weights": [400, 500, 700],
              "styles": ["normal", "italic"],
              "defSubset": "latin",
              "variable": true,
              "lastModified": "2025-01-20",
              "category": "sans-serif",
              "license": "OFL-1.1",
              "source": "https://github.com/tokotype/PlusJakartaSans",
              "unexpectedField": true,
              "variants": {
                "400": {
                  "normal": {
                    "latin": {
                      "url": {
                        "woff2": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-400-normal.woff2",
                        "woff": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-400-normal.woff",
                        "ttf": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-400-normal.ttf"
                      }
                    }
                  },
                  "italic": {
                    "latin": {
                      "url": {
                        "woff2": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-400-italic.woff2",
                        "ttf": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-400-italic.ttf"
                      }
                    }
                  }
                },
                "500": {
                  "normal": {
                    "latin": {
                      "url": {
                        "woff2": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-500-normal.woff2",
                        "ttf": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-500-normal.ttf"
                      }
                    }
                  }
                },
                "700": {
                  "normal": {
                    "latin": {
                      "url": {
                        "woff2": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-700-normal.woff2",
                        "ttf": "https://cdn.jsdelivr.net/fontsource/fonts/plus-jakarta-sans@latest/latin-700-normal.ttf"
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val detail = FontsourceParser.parseDetail(raw)
        assertNotNull(detail)
        detail!!
        assertEquals("Plus Jakarta Sans", detail.family)
        assertEquals("https://github.com/tokotype/PlusJakartaSans", detail.source)
        assertNull(detail.resolvedAuthorText())

        val normalOnly = FontsourceParser.selectTtfVariants(
            detail = detail,
            requestedWeights = listOf(400, 500, 700),
            includeItalic = false,
            requestedSubsets = listOf("latin"),
        )
        assertEquals(3, normalOnly.size)
        assertTrue(normalOnly.all { it.ttfUrl.endsWith(".ttf") })
        assertEquals(listOf("latin-400-normal.ttf", "latin-500-normal.ttf", "latin-700-normal.ttf"), normalOnly.map { it.targetFileName })

        val withItalic = FontsourceParser.selectTtfVariants(
            detail = detail,
            requestedWeights = listOf(400, 500, 700),
            includeItalic = true,
            requestedSubsets = listOf("latin"),
        )
        assertEquals(4, withItalic.size)
        assertTrue(withItalic.any { it.style == "italic" && it.weight == 400 && it.targetFileName == "latin-400-italic.ttf" })

        val preview = FontsourceParser.selectPreviewTtfVariant(detail)
        assertNotNull(preview)
        assertEquals("latin-400-normal.ttf", preview!!.targetFileName)
        assertTrue(preview.ttfUrl.endsWith(".ttf"))
    }

    @Test
    fun selectTtfVariants_rejectsWoffOnlyEntriesAndFallsBackToClosestValidTtf() {
        val detail = FontsourceDetailResponse(
            id = "test-font",
            family = "Test Font",
            defSubset = "latin",
            styles = listOf("normal"),
            variants = mapOf(
                // Weight 400 only has woff2, no ttf!
                "400" to mapOf(
                    "normal" to mapOf(
                        "latin" to FontsourceVariantEntry(
                            url = FontsourceUrlBundle(
                                woff2 = "https://example.com/latin-400-normal.woff2",
                                woff = "https://example.com/latin-400-normal.woff",
                                ttf = null,
                            ),
                        ),
                    ),
                ),
                // Weight 600 has valid .ttf
                "600" to mapOf(
                    "normal" to mapOf(
                        "latin" to FontsourceVariantEntry(
                            url = FontsourceUrlBundle(
                                woff2 = "https://example.com/latin-600-normal.woff2",
                                ttf = "https://example.com/latin-600-normal.ttf?v=1",
                            ),
                        ),
                    ),
                ),
            ),
        )

        val picked = FontsourceParser.selectTtfVariants(
            detail = detail,
            requestedWeights = listOf(400),
            includeItalic = false,
            requestedSubsets = listOf("cyrillic"), // requested subset absent -> fallback to latin/defSubset
        )
        assertEquals(1, picked.size)
        assertEquals(600, picked[0].weight)
        assertEquals("latin", picked[0].subset)
        assertTrue(picked[0].ttfUrl.contains(".ttf"))
        assertEquals("latin-600-normal.ttf", picked[0].targetFileName)
    }

    @Test
    fun sanitizeFontIdAndFileName_preventsPathTraversalAndInvalidExtensions() {
        assertEquals("etc-passwd", FontsourceParser.sanitizeFontId("../../etc/passwd"))
        assertEquals("custom-font", FontsourceParser.sanitizeFontId("...///"))
        assertEquals("plus_jakarta_sans", FontsourceParser.sanitizeFontId("Plus_Jakarta_Sans"))
        assertEquals("my_font-1.0", FontsourceParser.sanitizeFontId("  My_Font-1.0  "))

        val safeFileName = FontsourceParser.buildVariantFileName(
            subset = "../latin/ext",
            weight = 9999,
            style = "italic;rm",
            extension = "woff2", // disallowed -> forced to ttf
        )
        assertFalse(safeFileName.contains('/'))
        assertFalse(safeFileName.contains(".."))
        assertTrue(safeFileName.endsWith(".ttf"))
        assertEquals("---latin-ext-1000-italicrm.ttf", safeFileName)
    }

    @Test
    fun filterAndSortCatalog_supportsFuzzySearchFiltersAndSorting() {
        val items = listOf(
            FontsourceListItem(
                id = "poppins",
                family = "Poppins",
                subsets = listOf("latin", "devanagari"),
                category = "sans-serif",
                variable = false,
                lastModified = "2024-01-01",
                popularityRank = 2,
            ),
            FontsourceListItem(
                id = "inter",
                family = "Inter",
                subsets = listOf("latin", "cyrillic"),
                category = "sans-serif",
                variable = true,
                lastModified = "2025-02-01",
                popularityRank = 1,
            ),
            FontsourceListItem(
                id = "playfair-display",
                family = "Playfair Display",
                subsets = listOf("latin"),
                category = "serif",
                variable = true,
                lastModified = "2024-05-01",
                popularityRank = 10,
            ),
        )

        // Subsequence fuzzy query ("ppns" -> Poppins)
        val fuzzy = FontsourceParser.filterAndSortCatalog(
            items = items,
            query = "ppns",
            category = null,
            subset = null,
            variableOnly = false,
            downloadedOnly = false,
            downloadedIds = emptySet(),
            sortOrder = FontSortOrder.ALPHABETICAL,
        )
        assertEquals(listOf("poppins"), fuzzy.map { it.id })

        // Category + variable + subset filter sorted by newest
        val filtered = FontsourceParser.filterAndSortCatalog(
            items = items,
            query = "",
            category = "sans-serif",
            subset = "cyrillic",
            variableOnly = true,
            downloadedOnly = false,
            downloadedIds = emptySet(),
            sortOrder = FontSortOrder.NEWEST,
        )
        assertEquals(listOf("inter"), filtered.map { it.id })

        // Downloaded-only sorted by popularity
        val downloadedPopular = FontsourceParser.filterAndSortCatalog(
            items = items,
            query = "",
            category = null,
            subset = null,
            variableOnly = false,
            downloadedOnly = true,
            downloadedIds = setOf("poppins", "inter"),
            sortOrder = FontSortOrder.POPULAR,
        )
        assertEquals(listOf("inter", "poppins"), downloadedPopular.map { it.id })
    }

    @Test
    fun googleMetadataAndCss2Parser_extractsNonIconFontsAndDirectTtfUrls() {
        val metaRaw = """
            )]}'
            {
              "familyMetadataList": [
                {
                  "family": "Roboto",
                  "category": "Sans Serif",
                  "subsets": ["latin", "latin-ext"],
                  "fonts": {"400": {}, "400i": {}, "700": {}},
                  "axes": [{"tag": "wght"}],
                  "designers": ["Christian Robertson"],
                  "lastModified": "2025-09-08",
                  "popularity": 1
                },
                {
                  "family": "Material Symbols Outlined",
                  "category": "Icons",
                  "subsets": ["latin"],
                  "fonts": {"400": {}}
                }
              ]
            }
        """.trimIndent()

        val catalog = MultiSourceFontParsers.parseGoogleMetadataCatalog(metaRaw)
        assertEquals(1, catalog.size)
        val roboto = catalog[0]
        assertEquals("gf-roboto", roboto.id)
        assertEquals("sans-serif", roboto.category)
        assertTrue(roboto.variable)
        assertEquals(listOf(400, 700), roboto.weights)
        assertEquals(listOf("normal", "italic"), roboto.styles)

        val cssUrl = MultiSourceFontParsers.buildGoogleCss2Url(roboto.family, roboto.rawVariantKeys)
        assertTrue(cssUrl.contains("ital,wght@0,400;0,700;1,400"))

        val cssResponse = """
            @font-face {
              font-family: 'Roboto';
              font-style: italic;
              font-weight: 400;
              src: url(https://fonts.gstatic.com/s/roboto/v49/KFOKCnqEu92Fr1Mu53ZEC9_Vu3r1gIhOszmOClHrs6ljXfMMLoHQiA8.ttf) format('truetype');
            }
            @font-face {
              font-family: 'Roboto';
              font-style: normal;
              font-weight: 700;
              src: url(https://fonts.gstatic.com/s/roboto/v49/KFO7CnqEu92Fr1ME7kSn66aGLdTylUAMa3yUBA.ttf) format('truetype');
            }
        """.trimIndent()

        val detail = FontsourceDetailResponse(
            id = roboto.id,
            family = roboto.family,
            subsets = roboto.subsets,
            weights = roboto.weights,
            styles = roboto.styles,
            providerId = FontSourceProvider.GOOGLE_FONTS.id,
            variants = MultiSourceFontParsers.parseGoogleCss2Variants(cssResponse, roboto.subsets),
        )
        val selected = FontsourceParser.selectTtfVariants(
            detail = detail,
            requestedWeights = listOf(700),
            includeItalic = false,
            requestedSubsets = listOf("latin", "latin-ext"),
        )
        assertEquals(1, selected.size)
        assertTrue(selected[0].ttfUrl.startsWith("https://fonts.gstatic.com/"))
        assertTrue(selected[0].ttfUrl.endsWith(".ttf"))
    }

    @Test
    fun fontshareAndDaFontParsers_parseCardsAndInferArchiveWeights() {
        val fsJson = """
            {
              "fonts": [
                {
                  "slug": "satoshi",
                  "name": "Satoshi",
                  "category": "Sans",
                  "designers": [{"name": "Deni Anggara"}],
                  "styles": [{"weight": {"number": 400}, "is_italic": false}, {"weight": {"number": 700}, "is_italic": true}],
                  "is_top": true,
                  "inserted_at": "2023-08-01T00:00:00Z"
                }
              ]
            }
        """.trimIndent()
        val fsItems = MultiSourceFontParsers.parseFontshareCatalog(fsJson)
        assertEquals(1, fsItems.size)
        assertEquals("fs-satoshi", fsItems[0].id)
        assertEquals("https://api.fontshare.com/v2/fonts/download/satoshi", fsItems[0].downloadArchiveUrl)

        val dafontHtml = """
            <div class="lv1left dfbg">1. <a href="cream_cake.font">Cream Cake</a> by <a href="profile.php">Ef Studio</a></div>
            <div class="lv1right dfbg"><a href="theme.php?cat=603">Script</a> &gt; <a href="theme.php?cat=603">Handwritten</a></div>
            <div class="dlbox"><a class="dl" title="252 KB" href="//dl.dafont.com/dl/?f=cream_cake">Download</a><a href="faq.php#copyright">Free for personal use</a></div>
            <div style="background-image:url(/img/preview/c/r/cream_cake0.png)"></div>

            <div class="lv1left dfbg">Cream Script &agrave; by <a href="profile.php">Test Author</a></div>
            <div class="lv1right dfbg">Script &gt; <a href="theme.php?cat=601">Calligraphy</a></div>
            <div class="dlbox"><a class="dl" title="1.5 MB" href="https://dl.dafont.com/dl/?f=cream_script">Download</a><a href="faq.php#copyright">100% Free</a></div>
        """.trimIndent()
        val dfItems = MultiSourceFontParsers.parseDaFontHtml(dafontHtml)
        assertEquals(2, dfItems.size)
        assertEquals("df-cream_cake", dfItems[0].id)
        assertEquals("Cream Cake", dfItems[0].family)
        assertEquals("Ef Studio", dfItems[0].designers.first())
        assertEquals("252 KB", dfItems[0].archiveSizeLabel)
        assertEquals("https://www.dafont.com/img/preview/c/r/cream_cake0.png", dfItems[0].previewImageUrl)
        assertEquals("https://dl.dafont.com/dl/?f=cream_cake", dfItems[0].downloadArchiveUrl)

        assertEquals("df-cream_script", dfItems[1].id)
        assertTrue(dfItems[1].family.startsWith("Cream Script"))
        assertEquals(700 to "italic", MultiSourceFontParsers.inferWeightAndStyleFromFileName("Satoshi-BoldItalic.otf"))
        assertEquals(500 to "normal", MultiSourceFontParsers.inferWeightAndStyleFromFileName("Poppins-Medium.ttf"))
    }
}
