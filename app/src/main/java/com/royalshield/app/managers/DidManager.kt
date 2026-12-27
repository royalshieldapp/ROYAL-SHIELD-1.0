package com.royalshield.app.managers

import java.net.URI
import java.net.URISyntaxException

object DidManager {
    private const val SHARE_HOST = "studio.d-id.com"
    private const val SHARE_PATH = "/agents/share"
    private val agentId = Regex("[A-Za-z0-9_-]{1,100}")
    private val shareKey = Regex("[A-Za-z0-9_+=/%-]+")

    fun parseShareLink(input: String): String? {
        val link = input.trim()
        if (link.length !in 1..4096) return null
        val uri = try {
            URI(link)
        } catch (_: URISyntaxException) {
            return null
        }

        if (!uri.scheme.equals("https", ignoreCase = true) ||
            !uri.rawAuthority.equals(SHARE_HOST, ignoreCase = true) ||
            uri.rawPath != SHARE_PATH || uri.rawFragment != null
        ) return null

        val parameters = uri.rawQuery?.split('&')?.map { it.split('=', limit = 2) } ?: return null
        val id = parameters.singleOrNull { it.first() == "id" }?.getOrNull(1) ?: return null
        val key = parameters.singleOrNull { it.first() == "key" }?.getOrNull(1) ?: return null
        if (!agentId.matches(id) || !shareKey.matches(key)) return null

        // Keep only the agent credentials for the share page, in their original URL encoding.
        return "https://$SHARE_HOST$SHARE_PATH?id=$id&key=$key"
    }
}
