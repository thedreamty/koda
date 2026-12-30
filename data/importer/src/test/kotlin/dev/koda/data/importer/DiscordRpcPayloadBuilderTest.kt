package dev.koda.data.importer

import dev.koda.core.model.Track
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscordRpcPayloadBuilderTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun buildsIdentifyHeartbeatAndClearPayloads() {
        val fakeXsp = java.util.Base64.getEncoder().encodeToString(
            """{"os":"Android","browser":"Chrome","browser_version":"131.0.6778.200","client_build_number":354123}""".toByteArray(Charsets.UTF_8)
        )
        val identify = json.parseToJsonElement(
            DiscordRpcPayloadBuilder.buildIdentifyJson("abc", superPropertiesBase64 = fakeXsp)
        ).jsonObject
        assertEquals(2, identify["op"]?.jsonPrimitive?.int)
        val identifyData = identify["d"]!!.jsonObject
        assertEquals("abc", identifyData["token"]?.jsonPrimitive?.content)
        assertEquals(1767421, identifyData["capabilities"]?.jsonPrimitive?.int)
        assertEquals(false, identifyData["compress"]?.jsonPrimitive?.content?.toBooleanStrict())
        assertNull(identifyData["intents"])
        assertEquals("online", identifyData["presence"]?.jsonObject?.get("status")?.jsonPrimitive?.content)
        assertTrue(identifyData["client_state"]?.jsonObject?.containsKey("guild_versions") == true)
        val props = identifyData["properties"]!!.jsonObject
        assertEquals("Android", props["os"]?.jsonPrimitive?.content)
        assertEquals("Chrome", props["browser"]?.jsonPrimitive?.content)
        assertEquals("131.0.6778.200", props["browser_version"]?.jsonPrimitive?.content)
        assertEquals(354123, props["client_build_number"]?.jsonPrimitive?.int)

        val fallback = json.parseToJsonElement(DiscordRpcPayloadBuilder.buildIdentifyJson("abc")).jsonObject
        val fallbackProps = fallback["d"]!!.jsonObject["properties"]!!.jsonObject
        assertEquals("Android", fallbackProps["os"]?.jsonPrimitive?.content)
        assertEquals("Chrome", fallbackProps["browser"]?.jsonPrimitive?.content)
        assertEquals("stable", fallbackProps["release_channel"]?.jsonPrimitive?.content)
        assertEquals(
            "Mozilla/5.0 (Linux; Android 14; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
            sanitizeDiscordWebUserAgent("Mozilla/5.0 (Linux; Android 14; Pixel 9; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36")
        )

        val hbNull = json.parseToJsonElement(DiscordRpcPayloadBuilder.buildHeartbeatJson(null)).jsonObject
        assertEquals(1, hbNull["op"]?.jsonPrimitive?.int)
        assertTrue(hbNull["d"] is JsonNull)

        val hbSeq = json.parseToJsonElement(DiscordRpcPayloadBuilder.buildHeartbeatJson(42L)).jsonObject
        assertEquals(42L, hbSeq["d"]?.jsonPrimitive?.long)

        val clear = json.parseToJsonElement(DiscordRpcPayloadBuilder.buildClearPresenceJson()).jsonObject
        assertEquals(3, clear["op"]?.jsonPrimitive?.int)
        assertTrue(clear["d"]?.jsonObject?.get("activities")?.jsonArray?.isEmpty() == true)
    }

    @Test
    fun buildsTrackPresenceWithCoverVersionGithubAndTimestamps() {
        val track = Track(
            id = 1L,
            uri = "content://audio/1",
            title = "Midnight",
            artist = "Artist",
            album = "Album One",
            albumId = 2L,
            artworkUri = "https://example.com/cover.jpg",
            durationMs = 180_000L
        )
        val raw = DiscordRpcPayloadBuilder.buildTrackPresenceJson(
            track = track,
            positionMs = 30_000L,
            durationMs = 180_000L,
            appVersion = "1.1.0",
            largeImageAsset = "mp:external/hash/https/example.com/cover.jpg",
            nowMs = 1_000_000L
        )
        val root = json.parseToJsonElement(raw).jsonObject
        val act = root["d"]!!.jsonObject["activities"]!!.jsonArray[0].jsonObject

        assertEquals(2, act["type"]?.jsonPrimitive?.int)
        assertEquals(DISCORD_APP_ID, act["application_id"]?.jsonPrimitive?.content)
        assertEquals(1_000_000L, act["created_at"]?.jsonPrimitive?.long)
        assertEquals("Midnight", act["details"]?.jsonPrimitive?.content)
        assertEquals("Artist", act["state"]?.jsonPrimitive?.content)
        assertEquals(970_000L, act["timestamps"]?.jsonObject?.get("start")?.jsonPrimitive?.long)
        assertEquals(1_150_000L, act["timestamps"]?.jsonObject?.get("end")?.jsonPrimitive?.long)

        val assets = act["assets"]!!.jsonObject
        assertEquals("mp:external/hash/https/example.com/cover.jpg", assets["large_image"]?.jsonPrimitive?.content)
        assertEquals("Album One", assets["large_text"]?.jsonPrimitive?.content)
        assertEquals(DISCORD_SMALL_ASSET_ID, assets["small_image"]?.jsonPrimitive?.content)
        assertEquals("Koda v1.1.0 · $KODA_GITHUB_DISPLAY", assets["small_text"]?.jsonPrimitive?.content)

        assertEquals("GitHub · Koda v1.1.0", act["buttons"]?.jsonArray?.get(0)?.jsonPrimitive?.content)
        assertEquals(KODA_GITHUB_URL, act["metadata"]?.jsonObject?.get("button_urls")?.jsonArray?.get(0)?.jsonPrimitive?.content)
    }

    @Test
    fun fallsBackToSmallAssetAndPadsSingleCharFields() {
        val track = Track(
            id = 2L,
            uri = "content://audio/2",
            title = "A",
            artist = "B",
            album = "",
            albumId = 0L,
            artworkUri = null,
            durationMs = 0L
        )
        val raw = DiscordRpcPayloadBuilder.buildTrackPresenceJson(
            track = track,
            positionMs = 0L,
            durationMs = 0L,
            appVersion = "1.1.0",
            largeImageAsset = null
        )
        val act = json.parseToJsonElement(raw).jsonObject["d"]!!.jsonObject["activities"]!!.jsonArray[0].jsonObject
        assertEquals(2, act["details"]!!.jsonPrimitive.content.length)
        assertEquals(2, act["state"]!!.jsonPrimitive.content.length)
        assertEquals(DISCORD_SMALL_ASSET_ID, act["assets"]!!.jsonObject["large_image"]?.jsonPrimitive?.content)
        assertNull(act["timestamps"])
    }

    @Test
    fun parsesExternalAssetsUserNameAssetIdAndNormalizesToken() {
        assertEquals(
            "mp:external/abc/https/cdn.example.com/a.jpg",
            DiscordRpcPayloadBuilder.parseExternalAssetPath("""[{"url":"https://x","external_asset_path":"external/abc/https/cdn.example.com/a.jpg"}]""")
        )
        assertEquals(
            "Dreamty",
            DiscordRpcPayloadBuilder.parseUserDisplayName("""{"global_name":"Dreamty","username":"dreamty_id"}""")
        )
        assertEquals(
            "dreamty_id",
            DiscordRpcPayloadBuilder.parseUserDisplayName("""{"global_name":null,"username":"dreamty_id"}""")
        )
        assertEquals(
            "1587603361434312734",
            DiscordRpcPayloadBuilder.parseAssetIdByName(
                """[{"id":"1587603361434312734","type":1,"name":"koda-logo-transparent"}]""",
                "koda-logo-transparent"
            )
        )
        assertEquals("mfa.secret123", DiscordRpcPayloadBuilder.normalizeToken(""" "\"mfa.secret123\"" """))
        assertEquals("", DiscordRpcPayloadBuilder.normalizeToken("null"))
    }
}
