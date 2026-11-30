package com.anztdree.anztdroid.mcp.ui

internal enum class McpRoute { List, Catalog, Connect, Manage, Custom }

/**
 */
internal fun McpRoute.up(customFrom: McpRoute): McpRoute? = when (this) {
    McpRoute.List -> null
    McpRoute.Catalog -> McpRoute.List
    McpRoute.Connect -> McpRoute.Catalog
    McpRoute.Manage -> McpRoute.List
    McpRoute.Custom -> customFrom
}
