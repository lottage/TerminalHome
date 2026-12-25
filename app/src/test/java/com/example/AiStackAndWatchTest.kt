package com.example

import com.example.ai.AiStackConfig
import com.example.ai.AiStackSnapshot
import com.example.ai.GroveApprovalKind
import com.example.ai.WatchAgentState
import com.example.domain.AiStackClient
import com.example.ui.components.computeSlidingRosterWindow
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiStackAndWatchTest {

    @Test
    fun stackConfigNormalizesTailscaleHostAndPorts() {
        val cfg = AiStackConfig(
            host = "100.64.0.12",
            lodestonePort = 8000,
            stoneSagePort = 8888
        )
        assertTrue(cfg.isConfigured())
        assertEquals("http://100.64.0.12:8000", cfg.lodestoneBaseUrl())
        assertEquals("http://100.64.0.12:8888", cfg.stoneSageBaseUrl())

        val withSchemeAndPort = AiStackConfig(
            host = "http://homelab.tailnet.ts.net:9999/",
            lodestonePort = 8001,
            stoneSagePort = 8889
        )
        assertEquals("http://homelab.tailnet.ts.net:8001", withSchemeAndPort.lodestoneBaseUrl())
        assertEquals("http://homelab.tailnet.ts.net:8889", withSchemeAndPort.stoneSageBaseUrl())
    }

    @Test
    fun detectApprovalPromptMatchesStoneSageCourageAsks() {
        assertTrue(AiStackClient.detectApprovalPrompt("Shall I turn off the office lights?"))
        assertTrue(AiStackClient.detectApprovalPrompt("Please reply yes to approve unlocking the garage."))
        assertTrue(AiStackClient.detectApprovalPrompt("Confirm running scene bedtime?"))
        assertFalse(AiStackClient.detectApprovalPrompt("The living room temperature is 71 degrees."))
    }

    @Test
    fun stackSnapshotCountsActiveAgentsDynamically() {
        val snap = AiStackSnapshot(
            isReachable = true,
            agents = listOf(
                WatchAgentState("coordinator", "run"),
                WatchAgentState("worker", "idle"),
                WatchAgentState("computer", "wait"),
                WatchAgentState("boost", "idle"),
                WatchAgentState("grove", "run")
            )
        )
        assertEquals(3, snap.activeAgentCount)
    }

    @Test
    fun parseGroveWorldExtractsDossiersLogsAndMultiOptionApprovals() {
        val worldJson = JSONObject().apply {
            put("residents", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", "archimedes")
                    put("name", "Archimedes")
                    put("zone", "reading_garden")
                    put("status", "Reading Meditations")
                    put("avatar", JSONObject().put("archetype", "scholar"))
                    put("goal", JSONObject().put("title", "Synthesize Stoic geometry"))
                    put("soul_matrix", JSONObject().apply {
                        put("epithet", "The Rationalist")
                        put("biochem", JSONObject().put("atp_energy", 0.74))
                        put("episodic_memories", JSONArray().put(JSONObject().put("summary", "Debated Orin at Agora fountain.")))
                    })
                    put("civilization", JSONObject().apply {
                        put("glucose", 0.92)
                        put("coins", 28)
                        put("day_fortune", JSONObject().put("label", "Golden Dawn").put("xp_mult", 1.35))
                        put("skills", JSONObject().apply {
                            put("archival_lore", JSONObject().put("level", 6).put("xp", 510.0))
                            put("architecture_carpentry", JSONObject().put("level", 5).put("xp", 340.0))
                        })
                    })
                    put("library_bookmarks", JSONObject().apply {
                        put("meditations", JSONObject().put("title", "Meditations").put("chapter_number", 3).put("total_chapters", 5).put("updated_at", 100.0))
                    })
                })
                put(JSONObject().apply {
                    put("id", "hearth")
                    put("name", "Hearth")
                    put("zone", "makers_atelier")
                    put("status", "Forging lantern")
                    put("avatar", JSONObject().put("archetype", "construct"))
                })
            })
            put("exhibits", JSONArray().put(JSONObject().apply {
                put("author_id", "archimedes")
                put("kind", "blender_glb")
                put("title", "Astrolabe Spire")
                put("zone", "agora")
            }))
            put("chat", JSONArray().put(JSONObject().apply {
                put("author_id", "archimedes")
                put("zone", "reading_garden")
                put("text", "Symmetry requires load-bearing truth.")
            }))
            put("requests", JSONArray().put(JSONObject().apply {
                put("id", "req-42")
                put("status", "pending")
                put("author_id", "hearth")
                put("author_name", "Hearth")
                put("title", "Voronoi Mesh Cutter")
                put("rationale", "Need cellular lattice carving in Blender.")
                put("suggested_tool", JSONObject().put("name", "voronoi_carve"))
                put("watch_id", "a1b2c3")
            }))
            put("offspring_proposals", JSONArray().put(JSONObject().apply {
                put("id", "prop-7")
                put("status", "pending")
                put("parent_ids", JSONArray().put("hearth").put("sable"))
                put("parent_names", JSONArray().put("Hearth").put("Sable"))
                put("child_name", "Lyra")
                put("role", "Loom Weaver")
                put("pitch", "A Gen-3 soul uniting craft and verse.")
            }))
        }

        val (residents, approvals) = AiStackClient.parseGroveWorldJson(worldJson)
        assertEquals(2, residents.size)
        val arch = residents.first { it.id == "archimedes" }
        assertEquals("run", arch.status)
        assertEquals("The Rationalist", arch.role)
        assertTrue(arch.vitals.contains("ATP 74%"))
        assertTrue(arch.vitals.contains("28c"))
        assertTrue(arch.skills.contains("Lore:L6"))
        assertEquals("Meditations (Ch.3/5)", arch.bookmark)
        assertTrue(arch.logs.any { it.contains("Debated Orin") })
        assertTrue(arch.logs.any { it.contains("Astrolabe Spire") })
        assertTrue(arch.chats.any { it.contains("Symmetry requires") })

        val hearth = residents.first { it.id == "hearth" }
        assertEquals("wait", hearth.status) // Pending request marks resident as waiting

        assertEquals(2, approvals.size)
        val toolAsk = approvals.first { it.kind == GroveApprovalKind.TOOL_REQUEST }
        assertEquals("voronoi_carve", toolAsk.suggestedToolName)
        assertTrue("Expected >4 dynamic options", toolAsk.options.size >= 5)
        assertEquals("Grant + Tool", toolAsk.options.first())

        val lineageAsk = approvals.first { it.kind == GroveApprovalKind.OFFSPRING }
        assertEquals("Hearth & Sable", lineageAsk.authorOrParents)
        assertTrue("Expected >4 dynamic options", lineageAsk.options.size >= 5)
        assertEquals("Bless Child", lineageAsk.options.first())
    }

    @Test
    fun slidingRosterWindowCenters2SecondAutoCycledAgents() {
        val roster = (1..12).map { WatchAgentState("Soul$it", if (it % 2 == 0) "run" else "idle", archetype = "scholar") }

        val win0 = computeSlidingRosterWindow(roster, focusIdx = 0, maxVisible = 6)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), win0.map { it.first })

        val win6 = computeSlidingRosterWindow(roster, focusIdx = 6, maxVisible = 6)
        assertEquals(listOf(3, 4, 5, 6, 7, 8), win6.map { it.first })

        val win11 = computeSlidingRosterWindow(roster, focusIdx = 11, maxVisible = 6)
        assertEquals(listOf(6, 7, 8, 9, 10, 11), win11.map { it.first })
    }
}
