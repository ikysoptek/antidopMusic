/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.webtoon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebtoonEngineTest {

    @Test
    fun imageAndWebUrls_normalizeCleanly() {
        assertEquals(
            "https://webtoon-phinf.pstatic.net/20261209_204/poster.jpg?type=q70",
            WebtoonParser.normalizeImageUrl("/20261209_204/poster.jpg"),
        )
        assertEquals(
            "https://webtoon-phinf.pstatic.net/20261209_204/panel.png",
            WebtoonParser.normalizeImageUrl("http://webtoon-phinf.pstatic.net/20261209_204/panel.png", qualityParam = null),
        )
        assertEquals(
            "https://m.webtoons.com/id/action/lookism/list?title_no=532",
            WebtoonParser.normalizeWebUrl("/id/action/lookism/list?title_no=532"),
        )
        assertEquals(
            "https://m.webtoons.com/id/canvas/after-the-green-oath/list?title_no=953252",
            WebtoonParser.buildTitleUrl(953252L, WebtoonType.CANVAS, "canvas", "after-the-green-oath"),
        )
    }

    @Test
    fun parseRankingTitles_extractsRankDeltaAndType() {
        val sampleJson = """
            {
              "titleList": [
                {
                  "titleNo": 8077,
                  "title": "44th Period Survival Class",
                  "webtoonType": "WEBTOON",
                  "representGenre": "HORROR",
                  "posterThumbnail": "/20261207_85/thumb.jpg",
                  "likeitCount": 207153,
                  "titleGroupName": "44th-period-survival-class",
                  "rankInfo": {"currentRank": 1, "beforeRank": 8, "changeAmount": 7, "status": "UP"},
                  "titleBadges": ["NEW_EPISODE"],
                  "representGenreSeoCode": "horror",
                  "representGenreMessage": "Horor"
                }
              ]
            }
        """.trimIndent()

        val items = WebtoonParser.parseRankingTitles(sampleJson)
        assertEquals(1, items.size)
        val first = items.first()
        assertEquals(8077L, first.titleNo)
        assertEquals("44th Period Survival Class", first.title)
        assertEquals(WebtoonType.ORIGINALS, first.type)
        assertEquals(1, first.rankInfo?.currentRank)
        assertEquals(7, first.rankInfo?.changeAmount)
        assertTrue(first.isUp)
        assertEquals("https://webtoon-phinf.pstatic.net/20261207_85/thumb.jpg?type=q70", first.thumbnailUrl)
    }

    @Test
    fun parseOriginalsTitleDetail_extractsEmbeddedDtoAndAuthors() {
        val sampleHtml = """
            <html><head></head><body>
            <script>
            window.__titleHomeState__ = {
                imageDomain: 'https://webtoon-phinf.pstatic.net',
                dto: {
                    "point": {"pointMessage": "#2 di Aksi"},
                    "title": {
                        "titleNo": 532,
                        "title": "LOOKISM",
                        "titleGroupName": "lookism",
                        "titleStatusString": "Episode Baru Setiap Jumat",
                        "representGenre": {"seoCode": "action", "code": "ACTION", "displayName": "Aksi"},
                        "posterThumbnail": "/poster.jpg",
                        "synopsis": "Cowok ini punya 2 wujud!",
                        "readCount": 1227656499,
                        "favoriteCount": 4527269
                    },
                    "tag": {"tagList": ["Aksi", "Pertarungan"]},
                    "episodeMeta": {
                        "totalEpisodeCount": 630,
                        "firstEpisodeNo": 1,
                        "lastEpisodeNo": 630,
                        "firstEpisodeViewerMobileWebUrl": "https://m.webtoons.com/id/action/lookism/ep01/viewer?title_no=532&episode_no=1"
                    },
                    "authors": [{"name": "Taejoon Park", "authorType": "CREATED_BY", "otherTitleList": []}],
                    "relatedTitles": []
                }
            };
            </script>
            </body></html>
        """.trimIndent()

        val detail = WebtoonParser.parseTitleDetailHtml(
            html = sampleHtml,
            fallbackTitleNo = 532L,
            fallbackType = WebtoonType.ORIGINALS,
            fallbackUrl = "https://m.webtoons.com/id/a/b/list?title_no=532",
        )
        assertNotNull(detail)
        assertEquals("LOOKISM", detail!!.title)
        assertEquals(630, detail.totalEpisodeCount)
        assertEquals(630, detail.lastEpisodeNo)
        assertEquals("#2 di Aksi", detail.pointBadge)
        assertEquals(listOf("Aksi", "Pertarungan"), detail.tags)
        assertEquals("Taejoon Park", detail.authors.first().name)
    }

    @Test
    fun parseViewerImageListAndLinks_extractsUnquotedJsObjectsAndPrevNext() {
        val viewerHtml = """
            <html><body>
            <h1 class="subj_episode">Ep.02</h1>
            <a href="https://m.webtoons.com/id/action/lookism/ep01/viewer?title_no=532&episode_no=1" class="pg_prev _prevEpisode">Prev</a>
            <a href="https://m.webtoons.com/id/action/lookism/ep03/viewer?title_no=532&episode_no=3" class="pg_next _nextEpisode">Next</a>
            <script type="text/javascript">
            var imageList = [
                {
                    url: "https://webtoon-phinf.pstatic.net/p1.png"
                    , spec: "PNG"
                    , width: 800
                    , height: 1000
                    , backgroundColor: "#FFFFFF"
                    , sortOrder: 0
                },
                {
                    url: "https://webtoon-phinf.pstatic.net/p2.jpg"
                    , spec: "JPG"
                    , width: 700
                    , height: 1400
                    , backgroundColor: "#000000"
                    , sortOrder: 1
                }
            ];
            window.__viewerState__ = {
                scrollViewerParam: { titleNo: 532, titleName: "LOOKISM", genreName: "Aksi", episodeNo: 2 },
                webtoonType: 'webtoon'
            };
            </script>
            </body></html>
        """.trimIndent()

        val data = WebtoonParser.parseEpisodeViewerHtml(viewerHtml, fallbackTitleNo = 532L, fallbackEpisodeNo = 2)
        assertEquals(2, data.images.size)
        assertEquals("https://webtoon-phinf.pstatic.net/p1.png", data.images[0].url)
        assertEquals(0.8f, data.images[0].aspectRatio, 0.01f)
        assertEquals(0.5f, data.images[1].aspectRatio, 0.01f)
        assertEquals("#000000", data.images[1].backgroundColor)
        assertEquals(1, data.prevEpisodeNo)
        assertEquals(3, data.nextEpisodeNo)
        assertEquals("LOOKISM", data.titleName)
        assertEquals("Ep.02", data.episodeTitle)
    }

    @Test
    fun parseSearchAndEpisodes_parsesBucketsAndCursor() {
        val searchJson = """
            {
              "result": {
                "webtoonResult": {"totalCount": 1, "titleList": [{"titleNo": 532, "title": "LOOKISM", "representGenre": "ACTION", "readCount": 1000}]},
                "challengeResult": {"totalCount": 1, "titleList": [{"titleNo": 999, "title": "Indie Karya", "representGenre": "COMEDY", "readCount": 500}]}
              },
              "success": true
            }
        """.trimIndent()
        val sRes = WebtoonParser.parseSearchResult("lookism", searchJson)
        assertEquals(1, sRes.originals.size)
        assertEquals(1, sRes.canvas.size)
        assertEquals(WebtoonType.CANVAS, sRes.canvas.first().type)

        val epJson = """
            {
              "result": {
                "episodeList": [
                  {"episodeNo": 10, "thumbnail": "/ep10.jpg", "episodeTitle": "Ep.10", "viewerLink": "/id/action/lookism/ep10/viewer?title_no=532&episode_no=10", "exposureDateMillis": 1700000000000, "displayUp": true, "hasBgm": true}
                ],
                "nextCursor": 11
              },
              "success": true
            }
        """.trimIndent()
        val page = WebtoonParser.parseEpisodesResponse(epJson)
        assertTrue(page.hasMore)
        assertEquals(11, page.nextCursor)
        assertEquals(10, page.episodes.first().episodeNo)
        assertTrue(page.episodes.first().isNew)
        assertTrue(page.episodes.first().hasBgm)
        assertFalse(WebtoonParser.formatCompactCount(1250000L).isBlank())
    }

    @Test
    fun komikuParser_extractsListingDetailAndViewerWithDataSrcAndNxpr() {
        val listingHtml = """
            <div class="bge">
              <div class="bgei">
                <a href="https://komiku.org/manga/komik-one-piece-indo/">
                  <img data-src="https://thumbnail.komiku.org/uploads/manga/one-piece.jpg" />
                  <div class="tpe1_inf"><b>Manga</b> Aksi</div>
                  <span class="up">Up 1</span>
                </a>
              </div>
              <div class="kan">
                <a href="https://komiku.org/manga/komik-one-piece-indo/"><h3>One Piece</h3></a>
                <span class="judul2">Aksi | 2 hari lalu</span>
                <p>Petualangan Luffy menjadi Raja Bajak Laut.</p>
                <div class="new1"><a href="/one-piece-chapter-1/"><span>Awal:</span><span>Chapter 1</span></a></div>
                <div class="new1"><a href="/one-piece-chapter-1201/"><span>Terbaru:</span><span>Chapter 1201</span></a></div>
              </div>
            </div>
        """.trimIndent()
        val items = KomikuParser.parseListingHtml(listingHtml)
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals(StoryServer.SERVER_2, item.server)
        assertEquals("One Piece", item.title)
        assertEquals("Manga", item.comicTypeLabel)
        assertEquals("Chapter 1201", item.latestChapterLabel)
        assertTrue(item.isUp)

        val detailHtml = """
            <html><body>
            <div id="Judul"><h1><span itemprop="name">One Piece</span></h1></div>
            <div class="ims"><img src="https://thumbnail.komiku.org/cover.jpg"/></div>
            <p class="desc">Sinopsis panjang One Piece.</p>
            <table class="inftable">
              <tr><td>Tipe:</td><td><strong>Manga</strong></td></tr>
              <tr><td>Pengarang:</td><td>Eiichiro Oda</td></tr>
              <tr><td>Status:</td><td>Ongoing</td></tr>
            </table>
            <ul class="genre"><li class="genre"><a href="/genre/action/">Action</a></li></ul>
            <table id="Daftar_Chapter">
              <tr><td class="judulseries"><a href="/one-piece-chapter-1201/">Chapter 1201</a></td><td class="tanggalseries">04/12/2026</td></tr>
              <tr><td class="judulseries"><a href="/one-piece-chapter-1200-5/">Chapter 1200.5</a></td><td class="tanggalseries">01/12/2026</td></tr>
              <tr><td class="judulseries"><a href="/one-piece-chapter-1200/">Chapter 1200</a></td><td class="tanggalseries">28/11/2026</td></tr>
            </table>
            </body></html>
        """.trimIndent()
        val detail = KomikuParser.parseDetailHtml(detailHtml, "https://komiku.org/manga/komik-one-piece-indo/")
        assertNotNull(detail)
        assertEquals(StoryServer.SERVER_2, detail!!.server)
        assertEquals("Eiichiro Oda", detail.authors.first().name)
        assertEquals(3, detail.episodes.size)
        assertEquals(3, detail.episodes.map { it.episodeNo }.toSet().size)

        val viewerHtml = """
            <html><body>
            <div id="Judul"><h1>One Piece Chapter 1200</h1></div>
            <div id="Baca_Komik">
              <img src="https://komiku.org/asset/img/opening.webp" />
              <img data-src="https://img.mangaku.top/upload5/one-piece/1200/1.webp" />
              <img data-src="https://img.mangaku.top/upload5/one-piece/1200/2.webp" />
            </div>
            <div class="nxpr">
              <a href="/one-piece-chapter-1199/" class="rl"><svg class="fa-caret-left"></svg></a>
              <a href="/manga/komik-one-piece-indo/" title="One Piece"><span>Daftar Chapter</span></a>
              <a href="/one-piece-chapter-1201/" class="rl"><svg class="fa-caret-right"></svg></a>
            </div>
            </body></html>
        """.trimIndent()
        val viewer = KomikuParser.parseViewerHtml(viewerHtml, "https://komiku.org/one-piece-chapter-1200/")
        assertNotNull(viewer)
        assertEquals(2, viewer!!.images.size)
        assertEquals("https://img.mangaku.top/upload5/one-piece/1200/1.webp", viewer.images[0].url)
        assertEquals("https://komiku.org/one-piece-chapter-1199/", viewer.prevEpisodeViewerUrl)
        assertEquals("https://komiku.org/one-piece-chapter-1201/", viewer.nextEpisodeViewerUrl)
        assertEquals("https://komiku.org/manga/komik-one-piece-indo/", viewer.canonicalTitleUrl)
    }

    @Test
    fun komiknesiaParser_extractsListingDetailAndTsReaderJson() {
        val listHtml = """
            <div class="listupd">
              <div class="bs"><div class="bsx"><a href="https://komiknesia.web.id/manga/page/2/">Page 2</a></div></div>
              <div class="bs"><div class="bsx">
                <a href="https://komiknesia.web.id/manga/solo-leveling/" title="Solo Leveling">
                  <div class="limit"><span class="type Manhwa">Manhwa</span><img src="https://i3.wp.com/komiknesia.web.id/cover.jpg"/></div>
                  <div class="bigor"><div class="tt">Solo Leveling</div><div class="adds"><div class="epxs">Chapter 179</div><div class="numscore">9.50</div></div></div>
                </a>
              </div></div>
            </div>
        """.trimIndent()
        val items = KomiknesiaParser.parseListingHtml(listHtml)
        assertEquals(1, items.size)
        assertEquals("Solo Leveling", items.first().title)
        assertEquals(StoryServer.SERVER_4, items.first().server)
        assertEquals("Manhwa", items.first().comicTypeLabel)
        assertEquals("Chapter 179", items.first().latestChapterLabel)

        val viewerHtml = """
            <html><body>
            <div class="headpost"><h1 class="entry-title">Solo Leveling Chapter 179</h1><div class="allc">Di <a href="https://komiknesia.web.id/manga/solo-leveling/">Solo Leveling</a></div></div>
            <script>
            ts_reader.run({"prevUrl":"https:\/\/komiknesia.web.id\/solo-leveling-chapter-178\/","nextUrl":"","sources":[{"source":"Main","images":["https:\/\/images.komiknesia.biz.id\/1.webp","https:\/\/images.komiknesia.biz.id\/2.webp"]}]});
            </script>
            </body></html>
        """.trimIndent()
        val viewer = KomiknesiaParser.parseViewerHtml(viewerHtml, "https://komiknesia.web.id/solo-leveling-chapter-179/")
        assertNotNull(viewer)
        assertEquals(StoryServer.SERVER_4, viewer!!.server)
        assertEquals(2, viewer.images.size)
        assertEquals("https://images.komiknesia.biz.id/1.webp", viewer.images[0].url)
        assertEquals("https://komiknesia.web.id/solo-leveling-chapter-178/", viewer.prevEpisodeViewerUrl)
        assertEquals(null, viewer.nextEpisodeViewerUrl)
    }

    @Test
    fun animePostSoftkomikKiryuuAndShinigamiParsers_extractMetadataAndPanels() {
        // Server 3 & Server 5 (AnimePost)
        val apListHtml = """
            <div class="animepost"><div class="animposx">
              <a href="https://bacakomik.my/komik/test-series/" title="Komik Test Series">
                <div class="limit"><span class="typeflag Manhwa"></span><img src="data:image/svg+xml..." data-lazy-src="https://i2.wp.com/bacakomik.my/cover.jpg"/></div>
                <div class="bigors"><div class="tt"><h4>Test Series</h4></div><div class="adds"><div class="lsch"><a href="#">Ch. 42</a></div></div></div>
              </a>
            </div></div>
        """.trimIndent()
        val apItems = AnimePostParser.parseListingHtml(apListHtml, StoryServer.SERVER_3, "https://bacakomik.my")
        assertEquals(1, apItems.size)
        assertEquals(StoryServer.SERVER_3, apItems.first().server)
        assertEquals("Test Series", apItems.first().title)
        assertEquals("Manhwa", apItems.first().comicTypeLabel)
        assertEquals("Ch. 42", apItems.first().latestChapterLabel)

        val apViewerHtml = """
            <html><body>
            <h1 class="entry-title">Test Series Chapter 42</h1>
            <div id="chimg-auh"><img data-fallbacks='["https://bukansiapasiapa.lol/p1.webp"]' src="data:image/svg+xml"/></div>
            <div class="nextprev">
              <a href="https://komikindo.ch/test-series-chapter-41/" rel="prev">Prev</a>
              <a href="https://komikindo.ch/komik/test-series/">Daftar Chapter</a>
              <a href="https://komikindo.ch/test-series-chapter-43/" rel="next">Next</a>
            </div>
            </body></html>
        """.trimIndent()
        val apViewer = AnimePostParser.parseViewerHtml(apViewerHtml, StoryServer.SERVER_5, "https://komikindo.ch", "https://komikindo.ch/test-series-chapter-42/")
        assertNotNull(apViewer)
        assertEquals("https://bukansiapasiapa.lol/p1.webp", apViewer!!.images.first().url)
        assertEquals("https://komikindo.ch/test-series-chapter-41/", apViewer.prevEpisodeViewerUrl)
        assertEquals("https://komikindo.ch/test-series-chapter-43/", apViewer.nextEpisodeViewerUrl)

        // Server 6 (Softkomik directory & search JSON)
        val skDirHtml = """
            <html><body><script id="__NEXT_DATA__" type="application/json">
            {"props":{"pageProps":{"initialData":{"data":[{"title":"Solo Leveling","title_slug":"solo-leveling","type":"manhwa","status":"completed","gambar":"cover.webp","latest_chapter":"179"}]}}}}
            </script></body></html>
        """.trimIndent()
        val skItems = SoftkomikParser.parseDirectoryHtml(skDirHtml)
        assertEquals(1, skItems.size)
        assertEquals("https://cover.softdevices.my.id/softkomik-cover/cover.webp", skItems.first().thumbnailUrl)
        assertEquals("Ch. 179", skItems.first().latestChapterLabel)

        // Server 7 (Kiryuu Inertia SSR)
        val krHtml = """
            <html><body><div id="app" data-page="{&quot;props&quot;:{&quot;manga&quot;:{&quot;id&quot;:239,&quot;title&quot;:&quot;One Piece&quot;,&quot;slug&quot;:&quot;one-piece&quot;,&quot;synopsis&quot;:&quot;Sea story&quot;,&quot;type&quot;:&quot;manga&quot;,&quot;poster&quot;:&quot;posters/op.jpg&quot;,&quot;chapters&quot;:[]},&quot;chapter&quot;:{&quot;chapter_number&quot;:1201,&quot;title&quot;:&quot;Chapter 1201&quot;,&quot;images&quot;:[{&quot;image_path&quot;:&quot;https://img.komiku.org/1.webp&quot;,&quot;order&quot;:0}]},&quot;prev&quot;:{&quot;chapter_number&quot;:1200},&quot;next&quot;:null}}"></div></body></html>
        """.trimIndent()
        val krViewer = KiryuuParser.parseViewerHtml(krHtml, "https://kiryuu.net/manga/one-piece/chapter/1201")
        assertNotNull(krViewer)
        assertEquals(StoryServer.SERVER_7, krViewer!!.server)
        assertEquals("https://img.komiku.org/1.webp", krViewer.images.first().url)
        assertEquals("https://kiryuu.net/manga/one-piece/chapter/1200", krViewer.prevEpisodeViewerUrl)

        // Server 8 (Shinigami REST JSON)
        val shViewerJson = """
            {"retcode":0,"data":{"manga_id":"m1","chapter_number":10,"chapter_title":"","base_url":"https://cdn.shinigami.gg","chapter":{"path":"/ch/10/","data":["p1.jpg","p2.jpg"]},"prev_chapter_id":"c9","prev_chapter_number":9,"next_chapter_id":null,"next_chapter_number":null}}
        """.trimIndent()
        val shViewer = ShinigamiParser.parseViewerJson(shViewerJson, "https://api.shinigami.io/v1/chapter/detail/c10")
        assertNotNull(shViewer)
        assertEquals(StoryServer.SERVER_8, shViewer!!.server)
        assertEquals(2, shViewer.images.size)
        assertEquals("https://cdn.shinigami.gg/ch/10/p1.jpg", shViewer.images.first().url)
        assertEquals("https://api.shinigami.io/v1/chapter/detail/c9", shViewer.prevEpisodeViewerUrl)
    }

    @Test
    fun storyServerAndReaderSettings_roundTripWithoutExternalBranding() {
        assertEquals(8, StoryServer.entries.size)
        assertEquals("Server 1", StoryServer.SERVER_1.displayName)
        assertEquals("Server 3", StoryServer.SERVER_3.displayName)
        assertEquals("Server 7", StoryServer.SERVER_7.displayName)
        assertEquals("Server 8", StoryServer.SERVER_8.displayName)
        assertEquals(StoryServer.SERVER_8, StoryServer.fromId("SERVER_9"))
        assertFalse(StoryServer.entries.any { it.id == "SERVER_9" })

        for (srv in StoryServer.entries) {
            val lower = srv.displayName.lowercase()
            assertFalse(lower.contains("webtoon"))
            assertFalse(lower.contains("komiku"))
            assertFalse(lower.contains("komiknesia"))
            assertFalse(lower.contains("bacakomik"))
            assertFalse(lower.contains("komikindo"))
            assertFalse(lower.contains("softkomik"))
            assertFalse(lower.contains("westmanga"))
            assertFalse(lower.contains("kiryuu"))
            assertFalse(lower.contains("shinigami"))
            assertFalse(lower.contains("batcave"))
        }

        val encoded = StoryReaderSettingsStore.encodeSettings(
            StoryReaderSettings(
                readingDirection = StoryReadingDirection.HORIZONTAL_RTL,
                background = StoryReaderBackground.SEPIA,
                widthMode = StoryReaderWidthMode.COMFORTABLE_PADDING,
                dimOverlayPercent = 0.25f,
                autoScrollEnabled = true,
                autoScrollSpeed = StoryAutoScrollSpeed.FAST,
                tapEdgeToTurn = false,
                keepScreenOn = true,
                showProgressBar = false,
                autoHideHudOnScroll = false,
                defaultServer = StoryServer.SERVER_8,
            )
        )
        val decoded = StoryReaderSettingsStore.decodeSettings(encoded)
        assertEquals(StoryReadingDirection.HORIZONTAL_RTL, decoded.readingDirection)
        assertEquals(StoryReaderBackground.SEPIA, decoded.background)
        assertEquals(StoryReaderWidthMode.COMFORTABLE_PADDING, decoded.widthMode)
        assertEquals(0.25f, decoded.dimOverlayPercent, 0.001f)
        assertTrue(decoded.autoScrollEnabled)
        assertEquals(StoryAutoScrollSpeed.FAST, decoded.autoScrollSpeed)
        assertFalse(decoded.tapEdgeToTurn)
        assertEquals(StoryServer.SERVER_8, decoded.defaultServer)

        val k1 = storyIdentityKey(StoryServer.SERVER_3, 100L, "https://bacakomik.my/komik/abc/")
        val k2 = storyIdentityKey(StoryServer.SERVER_5, 100L, "https://komikindo.ch/komik/abc/")
        assertFalse(k1 == k2)
    }
}
