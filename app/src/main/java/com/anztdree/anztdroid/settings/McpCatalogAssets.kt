package com.anztdree.anztdroid.settings

import android.content.Context
import com.anztdree.anztdroid.core.cap.mcp.McpCatalog
import com.anztdree.anztdroid.core.cap.mcp.McpCatalogParser

/**
 */
object McpCatalogAssets {
    const val ASSET_PATH = "mcp/catalog.json"

    val REQUIRED_LOCALES: List<String> = listOf("en", "zh", "zh-Hant", "ar", "fa", "ja", "ko", "es", "pt", "ru", "id", "tr")

    fun load(context: Context): McpCatalog = parse(
        context.assets.open(ASSET_PATH).use { it.readBytes().toString(Charsets.UTF_8) },
    )

    fun parse(text: String): McpCatalog = McpCatalogParser.parseLenient(text)
}
