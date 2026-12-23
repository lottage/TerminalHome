package com.example

import com.example.ai.AiStackConfig
import com.example.ai.AiStackSnapshot
import com.example.ai.WatchAgentState
import com.example.domain.AiStackClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
