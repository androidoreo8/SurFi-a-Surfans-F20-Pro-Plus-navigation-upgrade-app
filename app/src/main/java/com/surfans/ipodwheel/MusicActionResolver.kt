package com.surfans.ipodwheel

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

object MusicActionResolver {

    private data class CandidateMatch(
        val node: AccessibilityNodeInfo,
        val score: Int
    )

    fun tryClickOnScreen(
        root: AccessibilityNodeInfo?,
        actionType: RadialActionType,
        customQuery: String?,
        dispatchTap: (Float, Float) -> Unit
    ): Boolean {
        if (root == null) return false
        val pkg = root.packageName?.toString()?.lowercase(Locale.US).orEmpty()

        val profileTokens = playerSpecificTokens(pkg, actionType)
        val universalTokens = universalTokensFor(actionType, customQuery)
        if (profileTokens.isEmpty() && universalTokens.isEmpty()) return false

        val best = findBestCandidate(root, profileTokens, universalTokens) ?: return false
        val target = best.node
        if (clickNodeOrParent(target)) return true

        val bounds = Rect()
        target.getBoundsInScreen(bounds)
        if (!bounds.isEmpty) {
            dispatchTap(bounds.exactCenterX(), bounds.exactCenterY())
            return true
        }
        return false
    }

    private fun findBestCandidate(
        root: AccessibilityNodeInfo,
        profileTokens: List<String>,
        universalTokens: List<String>
    ): CandidateMatch? {
        var best: CandidateMatch? = null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (!node.isVisibleToUser) continue

            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                val score = scoreNode(node, profileTokens, universalTokens)
                if (score > 0 && (best == null || score > best.score)) {
                    best = CandidateMatch(node, score)
                }
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return best
    }

    private fun scoreNode(
        node: AccessibilityNodeInfo,
        profileTokens: List<String>,
        universalTokens: List<String>
    ): Int {
        val desc = node.contentDescription?.toString()?.lowercase(Locale.US).orEmpty()
        val text = node.text?.toString()?.lowercase(Locale.US).orEmpty()
        val rawId = node.viewIdResourceName?.lowercase(Locale.US).orEmpty()
        val viewId = rawId.substringAfter('/', rawId)

        if (desc.isEmpty() && text.isEmpty() && viewId.isEmpty()) return 0

        var score = 0

        // Player-specific resource IDs / exact hints get top priority
        for (token in profileTokens) {
            if (viewId.isNotEmpty() && (viewId == token || viewId.contains(token))) {
                score = maxOf(score, 125)
            }
            if (desc.isNotEmpty() && desc.contains(token)) {
                score = maxOf(score, 110)
            }
            if (text.isNotEmpty() && text.contains(token)) {
                score = maxOf(score, 100)
            }
        }

        // Universal keyword matching
        for (token in universalTokens) {
            if (desc.isNotEmpty()) {
                score = maxOf(score, if (desc == token) 95 else if (desc.contains(token)) 75 else 0)
            }
            if (text.isNotEmpty()) {
                score = maxOf(score, if (text == token) 90 else if (text.contains(token)) 65 else 0)
            }
            if (viewId.isNotEmpty() && viewId.contains(token.replace(" ", "_"))) {
                score = maxOf(score, 60)
            }
        }

        if (score == 0) return 0

        // Prefer nodes that are directly clickable or inside a clickable parent
        return if (hasClickableTarget(node)) score + 20 else score - 10
    }

    private fun hasClickableTarget(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable || node.isCheckable) return true
        var parent = node.parent
        var hops = 0
        while (parent != null && hops < 4) {
            if (parent.isClickable || parent.isCheckable) return true
            parent = parent.parent
            hops++
        }
        return false
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable || node.isCheckable) {
            if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        }
        var parent = node.parent
        var hops = 0
        while (parent != null && hops < 5) {
            if (parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            parent = parent.parent
            hops++
        }
        return false
    }

    private fun playerSpecificTokens(pkg: String, actionType: RadialActionType): List<String> {
        return when {
            // Poweramp
            pkg.contains("maxmpz.audioplayer") -> when (actionType) {
                RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle", "btn_shuffle")
                RadialActionType.MUSIC_REPEAT -> listOf("repeat", "btn_repeat")
                RadialActionType.MUSIC_LIKE -> listOf("rating", "like", "fav", "stars", "heart")
                RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("add to playlist", "playlist")
                RadialActionType.MUSIC_LIBRARY -> listOf("library", "folders", "all songs")
                RadialActionType.MUSIC_QUEUE -> listOf("queue")
                RadialActionType.MUSIC_SEARCH -> listOf("search")
                else -> emptyList()
            }
            // YouTube Music
            pkg.contains("youtube.music") -> when (actionType) {
                RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle", "shuffle_button")
                RadialActionType.MUSIC_REPEAT -> listOf("repeat", "repeat_button")
                RadialActionType.MUSIC_LIKE -> listOf("like", "like_button", "thumbs up")
                RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("save to playlist", "add to playlist", "save")
                RadialActionType.MUSIC_LIBRARY -> listOf("library")
                RadialActionType.MUSIC_QUEUE -> listOf("up next", "queue")
                RadialActionType.MUSIC_SEARCH -> listOf("search")
                else -> emptyList()
            }
            // Spotify
            pkg.contains("spotify") -> when (actionType) {
                RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle_button", "shuffle")
                RadialActionType.MUSIC_REPEAT -> listOf("repeat_button", "repeat")
                RadialActionType.MUSIC_LIKE -> listOf("heart_button", "add_to_collection", "like", "liked")
                RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("add to playlist", "add_to_playlist")
                RadialActionType.MUSIC_LIBRARY -> listOf("your library", "library_tab", "library")
                RadialActionType.MUSIC_QUEUE -> listOf("queue_button", "queue")
                RadialActionType.MUSIC_SEARCH -> listOf("search_tab", "search")
                else -> emptyList()
            }
            // Apple Music
            pkg.contains("apple.android.music") -> when (actionType) {
                RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle")
                RadialActionType.MUSIC_REPEAT -> listOf("repeat")
                RadialActionType.MUSIC_LIKE -> listOf("favorite", "favourite", "love", "add to library")
                RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("add to a playlist", "add to playlist")
                RadialActionType.MUSIC_LIBRARY -> listOf("library")
                RadialActionType.MUSIC_QUEUE -> listOf("playing next", "queue")
                RadialActionType.MUSIC_SEARCH -> listOf("search")
                else -> emptyList()
            }
            // Tidal
            pkg.contains("tidal") -> when (actionType) {
                RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle")
                RadialActionType.MUSIC_REPEAT -> listOf("repeat")
                RadialActionType.MUSIC_LIKE -> listOf("favorite", "favourite", "heart", "add to my collection")
                RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("add to playlist")
                RadialActionType.MUSIC_LIBRARY -> listOf("my collection", "collection", "library")
                RadialActionType.MUSIC_QUEUE -> listOf("play queue", "queue")
                RadialActionType.MUSIC_SEARCH -> listOf("search")
                else -> emptyList()
            }
            // Qobuz
            pkg.contains("qobuz") -> when (actionType) {
                RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle")
                RadialActionType.MUSIC_REPEAT -> listOf("repeat")
                RadialActionType.MUSIC_LIKE -> listOf("favorite", "favourite", "heart", "like")
                RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("add to playlist", "playlist")
                RadialActionType.MUSIC_LIBRARY -> listOf("my music", "favorites", "library")
                RadialActionType.MUSIC_QUEUE -> listOf("queue")
                RadialActionType.MUSIC_SEARCH -> listOf("search")
                else -> emptyList()
            }
            // HiBy Music & Surfans Stock Players
            pkg.contains("hiby") || pkg.contains("surfans") || pkg.contains("android.music") || pkg.contains("eleven") -> when (actionType) {
                RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle", "play_mode", "playmode", "random")
                RadialActionType.MUSIC_REPEAT -> listOf("repeat", "play_mode", "loop")
                RadialActionType.MUSIC_LIKE -> listOf("fav", "favorite", "collect", "like", "heart")
                RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("add to playlist", "add playlist", "playlist")
                RadialActionType.MUSIC_LIBRARY -> listOf("library", "music", "local", "folders", "songs")
                RadialActionType.MUSIC_QUEUE -> listOf("queue", "playing list", "playlist")
                RadialActionType.MUSIC_SEARCH -> listOf("search")
                else -> emptyList()
            }
            else -> emptyList()
        }
    }

    private fun universalTokensFor(
        actionType: RadialActionType,
        customQuery: String?
    ): List<String> = when (actionType) {
        RadialActionType.MUSIC_SHUFFLE -> listOf("shuffle", "random")
        RadialActionType.MUSIC_REPEAT -> listOf("repeat", "loop")
        RadialActionType.MUSIC_LIKE -> listOf("like", "favorite", "favourite", "heart", "love", "thumbs up", "save to library")
        RadialActionType.MUSIC_ADD_PLAYLIST -> listOf("add to playlist", "add to a playlist", "save to playlist", "add playlist", "playlist")
        RadialActionType.MUSIC_LIBRARY -> listOf("your library", "my music", "my collection", "library", "collection", "folders")
        RadialActionType.MUSIC_QUEUE -> listOf("up next", "playing next", "play queue", "queue")
        RadialActionType.MUSIC_SEARCH -> listOf("search", "find")
        RadialActionType.MUSIC_CUSTOM_LABEL -> customQuery
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { listOf(it.lowercase(Locale.US)) }
            ?: emptyList()
        else -> emptyList()
    }
}
