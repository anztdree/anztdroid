package com.anztdree.anztdroid.mcp.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class McpRouteTest {
    @Test
    fun backGoesUpOneLevelAtATime() {
        assertNull(McpRoute.List.up(McpRoute.List))
        assertEquals(McpRoute.List, McpRoute.Catalog.up(McpRoute.List))
        assertEquals(McpRoute.Catalog, McpRoute.Connect.up(McpRoute.List))
        assertEquals(McpRoute.List, McpRoute.Manage.up(McpRoute.List))
    }

    @Test
    fun customServerReturnsToWhereItWasOpened() {
        assertEquals(McpRoute.Catalog, McpRoute.Custom.up(McpRoute.Catalog))
        assertEquals(McpRoute.List, McpRoute.Custom.up(McpRoute.List))
        assertEquals(McpRoute.Manage, McpRoute.Custom.up(McpRoute.Manage))
    }
}
