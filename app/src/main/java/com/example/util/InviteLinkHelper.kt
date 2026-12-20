package com.example.util

import android.content.Intent
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class InviteMode(val wireValue: String, val label: String) {
    SIGN_IN("signin", "Assigned Admin Sign-In"),
    REQUEST_ACCESS("request", "New Device Request Access");

    companion object {
        fun fromRaw(raw: String?): InviteMode =
            if (raw.equals(REQUEST_ACCESS.wireValue, ignoreCase = true)) REQUEST_ACCESS else SIGN_IN
    }
}

data class PendingInvitePayload(
    val username: String = "",
    val workspaceName: String = "",
    val mode: InviteMode = InviteMode.SIGN_IN
)

object InviteLinkHelper {
    const val DEFAULT_GITHUB_PAGES_TEMPLATE = "https://<github-user>.github.io/<repo>"
    const val DEFAULT_SHARED_BASE_URL = ""
    const val APK_FILENAME = "PicnicPlanner.apk"
    const val DOWNLOAD_PAGE_FILENAME = "download.html"
    const val DEEP_LINK_SCHEME = "picnicplanner"
    const val DEEP_LINK_HOST = "invite"

    fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun isConfiguredHostingUrl(raw: String): Boolean {
        val normalized = normalizeBaseUrl(raw)
        if (normalized.isBlank()) return false
        return !normalized.contains("<") &&
            !normalized.contains(">") &&
            !normalized.contains("YOUR_USERNAME", ignoreCase = true)
    }

    fun sanitizeUsername(raw: String?): String =
        raw.orEmpty()
            .trim()
            .removePrefix("@")
            .filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
            .take(40)

    fun sanitizeWorkspaceName(raw: String?): String =
        raw.orEmpty().trim().replace(Regex("\\s+"), " ").take(60)

    fun buildDirectApkUrl(baseUrl: String = DEFAULT_SHARED_BASE_URL): String {
        val normalized = normalizeBaseUrl(baseUrl)
        return if (normalized.isBlank()) "" else "$normalized/$APK_FILENAME"
    }

    fun buildDownloadPageUrl(baseUrl: String = DEFAULT_SHARED_BASE_URL): String {
        val normalized = normalizeBaseUrl(baseUrl)
        return if (normalized.isBlank()) "" else "$normalized/$DOWNLOAD_PAGE_FILENAME"
    }

    fun buildInviteWebUrl(
        baseUrl: String = DEFAULT_SHARED_BASE_URL,
        workspaceName: String,
        username: String = "",
        mode: InviteMode = InviteMode.SIGN_IN
    ): String {
        val pageUrl = buildDownloadPageUrl(baseUrl)
        if (pageUrl.isBlank()) return ""
        val query = buildQueryParams(workspaceName, username, mode)
        return "$pageUrl?$query"
    }

    fun buildDeepLinkUri(
        workspaceName: String,
        username: String = "",
        mode: InviteMode = InviteMode.SIGN_IN
    ): String {
        val query = buildQueryParams(workspaceName, username, mode)
        return "$DEEP_LINK_SCHEME://$DEEP_LINK_HOST?$query"
    }

    fun buildInviteShareMessage(
        baseUrl: String = "",
        workspaceName: String,
        username: String = "",
        mode: InviteMode = InviteMode.SIGN_IN
    ): String {
        val safeWorkspace = sanitizeWorkspaceName(workspaceName).ifBlank { "Picnic Planner" }
        val safeUser = sanitizeUsername(username)
        val deepLink = buildDeepLinkUri(safeWorkspace, safeUser, mode)
        val hasHost = isConfiguredHostingUrl(baseUrl)
        val inviteUrl = if (hasHost) buildInviteWebUrl(baseUrl, safeWorkspace, safeUser, mode) else ""
        val apkUrl = if (hasHost) buildDirectApkUrl(baseUrl) else ""

        return buildString {
            appendLine("You're invited to $safeWorkspace on Picnic Planner!")
            if (safeUser.isNotBlank()) {
                appendLine("Username: @$safeUser")
            } else {
                appendLine("Onboarding: Request admin access after Google Sign-In")
            }
            if (hasHost) {
                appendLine()
                appendLine("1. Invite & QR Download Page:")
                appendLine(inviteUrl)
                appendLine()
                appendLine("2. Direct APK Download:")
                appendLine(apkUrl)
                appendLine()
                appendLine("3. Already installed? Open directly:")
                appendLine(deepLink)
            } else {
                appendLine()
                appendLine("Open directly on an Android device with Picnic Planner installed:")
                appendLine(deepLink)
            }
            appendLine()
            append("Ask biswo.py separately for your personal password and workspace Shared Key.")
        }
    }

    fun parseDeepLinkIntent(intent: Intent?): PendingInvitePayload? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val uriString = intent.dataString ?: intent.data?.toString() ?: return null
        return parseInviteUriString(uriString)
    }

    fun parseInviteUriString(uriString: String?): PendingInvitePayload? {
        if (uriString.isNullOrBlank()) return null
        return try {
            val uri = URI(uriString.trim())
            if (!uri.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true) ||
                !uri.host.equals(DEEP_LINK_HOST, ignoreCase = true)
            ) {
                return null
            }
            val rawQuery = uri.rawQuery.orEmpty()
            val params = mutableMapOf<String, String>()
            if (rawQuery.isNotBlank()) {
                rawQuery.split("&").forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx > 0) {
                        val k = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name())
                        val v = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name())
                        params[k.lowercase()] = v
                    }
                }
            }
            val cleanUsername = sanitizeUsername(params["username"] ?: params["user"])
            val cleanWorkspace = sanitizeWorkspaceName(params["workspace"] ?: params["ws"])
            val mode = InviteMode.fromRaw(params["mode"])
            if (cleanUsername.isBlank() && cleanWorkspace.isBlank() && params["mode"].isNullOrBlank()) {
                return null
            }
            PendingInvitePayload(
                username = cleanUsername,
                workspaceName = cleanWorkspace,
                mode = mode
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun buildQueryParams(
        workspaceName: String,
        username: String,
        mode: InviteMode
    ): String {
        val pairs = mutableListOf<String>()
        val cleanWorkspace = sanitizeWorkspaceName(workspaceName).ifBlank { "Picnic Planner" }
        val cleanUsername = sanitizeUsername(username)
        if (cleanUsername.isNotBlank()) {
            pairs += "username=${urlEncode(cleanUsername)}"
        }
        pairs += "workspace=${urlEncode(cleanWorkspace)}"
        pairs += "mode=${urlEncode(mode.wireValue)}"
        return pairs.joinToString("&")
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
