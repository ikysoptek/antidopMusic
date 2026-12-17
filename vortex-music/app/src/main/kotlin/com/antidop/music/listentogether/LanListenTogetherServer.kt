/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.listentogether

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import timber.log.Timber
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Embedded local WebSocket server for offline / LAN "Listen Together" feature.
 * Runs directly on the Host's Android device over Wi-Fi or Hotspot.
 */
class LanListenTogetherServer(
    port: Int = DEFAULT_PORT
) : WebSocketServer(InetSocketAddress(port)) {

    companion object {
        const val DEFAULT_PORT = 8887
        private const val TAG = "LanListenTogetherServer"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    data class UserSession(
        val userId: String,
        val username: String,
        var isHost: Boolean,
        val sessionToken: String
    )

    data class PendingJoin(
        val userId: String,
        val username: String,
        val conn: WebSocket
    )

    @Volatile var roomCode: String = generateRoomCode()
        private set

    @Volatile var hostId: String? = null
        private set

    private var hostConn: WebSocket? = null

    private val sessions = ConcurrentHashMap<WebSocket, UserSession>()
    private val pendingJoins = ConcurrentHashMap<String, PendingJoin>()
    private val pendingSuggestions = ConcurrentHashMap<String, TrackInfo>()

    // Room playback state
    @Volatile private var currentTrack: TrackInfo? = null
    @Volatile private var isPlaying: Boolean = false
    @Volatile private var position: Long = 0L
    @Volatile private var lastUpdate: Long = System.currentTimeMillis()
    @Volatile private var volume: Float = 1.0f
    private val queue = CopyOnWriteArrayList<TrackInfo>()
    private val bufferingUsers = ConcurrentHashMap.newKeySet<String>()

    init {
        isReuseAddr = true
        isTcpNoDelay = true
    }

    override fun onStart() {
        Timber.tag(TAG).i("LAN WebSocket server started on port %d, room code: %s", port, roomCode)
    }

    override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
        Timber.tag(TAG).d("Client connected from: %s", conn.remoteSocketAddress)
    }

    override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
        val session = sessions.remove(conn)
        if (session != null) {
            Timber.tag(TAG).i("User %s (%s) disconnected", session.username, session.userId)
            bufferingUsers.remove(session.userId)

            // Broadcast user_left
            val userLeftMsg = buildEnvelope(
                MessageTypes.USER_LEFT,
                json.encodeToJsonElement(UserLeftPayload.serializer(), UserLeftPayload(session.userId, session.username))
            )
            broadcastToAll(userLeftMsg)

            if (session.isHost) {
                hostConn = null
                // If there are other connected users, transfer host to next oldest session
                val nextHostEntry = sessions.entries.firstOrNull()
                if (nextHostEntry != null) {
                    val nextSession = nextHostEntry.value
                    nextSession.isHost = true
                    hostId = nextSession.userId
                    hostConn = nextHostEntry.key

                    val hostChangedMsg = buildEnvelope(
                        MessageTypes.HOST_CHANGED,
                        json.encodeToJsonElement(
                            HostChangedPayload.serializer(),
                            HostChangedPayload(nextSession.userId, nextSession.username)
                        )
                    )
                    broadcastToAll(hostChangedMsg)
                    Timber.tag(TAG).i("Host transferred to %s", nextSession.username)
                }
            }
        }

        // Clean pending joins for this connection
        pendingJoins.entries.removeIf { it.value.conn == conn }
    }

    override fun onMessage(conn: WebSocket, message: String) {
        try {
            val root = json.parseToJsonElement(message).jsonObject
            val type = root["type"]?.jsonPrimitive?.content ?: return
            val payload = root["payload"]?.jsonObject

            handleMessage(conn, type, payload)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error processing incoming message: %s", message)
        }
    }

    override fun onError(conn: WebSocket?, ex: Exception) {
        Timber.tag(TAG).e(ex, "LAN WebSocket error on connection %s", conn?.remoteSocketAddress)
    }

    private fun handleMessage(conn: WebSocket, type: String, payload: JsonObject?) {
        val session = sessions[conn]

        when (type) {
            MessageTypes.CREATE_ROOM -> {
                val username = payload?.get("username")?.jsonPrimitive?.content?.ifBlank { "Host" } ?: "Host"
                val newUserId = "user_" + UUID.randomUUID().toString().take(8)
                val newSessionToken = "sess_" + UUID.randomUUID().toString().replace("-", "")

                hostId = newUserId
                hostConn = conn
                val newSession = UserSession(newUserId, username, isHost = true, newSessionToken)
                sessions[conn] = newSession

                val res = json.encodeToJsonElement(
                    RoomCreatedPayload.serializer(),
                    RoomCreatedPayload(roomCode, newUserId, newSessionToken)
                )
                conn.send(buildEnvelope(MessageTypes.ROOM_CREATED, res))
                Timber.tag(TAG).i("Room %s created by %s (%s)", roomCode, username, newUserId)
            }

            MessageTypes.JOIN_ROOM -> {
                val targetCode = payload?.get("room_code")?.jsonPrimitive?.content?.uppercase()?.trim() ?: ""
                val username = payload?.get("username")?.jsonPrimitive?.content?.ifBlank { "Guest" } ?: "Guest"

                // In LAN mode, accept matching roomCode or wildcards
                if (targetCode.isNotBlank() && targetCode != roomCode && targetCode != "LAN") {
                    val err = json.encodeToJsonElement(
                        ErrorPayload.serializer(),
                        ErrorPayload("ROOM_NOT_FOUND", "Kode ruang tidak cocok dengan host ($roomCode)")
                    )
                    conn.send(buildEnvelope(MessageTypes.ERROR, err))
                    return
                }

                val guestUserId = "user_" + UUID.randomUUID().toString().take(8)
                pendingJoins[guestUserId] = PendingJoin(guestUserId, username, conn)

                // Notify host
                val hConn = hostConn
                if (hConn != null && hConn.isOpen) {
                    val joinReq = json.encodeToJsonElement(
                        JoinRequestPayload.serializer(),
                        JoinRequestPayload(guestUserId, username)
                    )
                    hConn.send(buildEnvelope(MessageTypes.JOIN_REQUEST, joinReq))
                    Timber.tag(TAG).i("Join request from %s sent to host", username)
                } else {
                    // Auto-approve if host connection isn't explicitly separate
                    approveJoinInternal(guestUserId)
                }
            }

            MessageTypes.APPROVE_JOIN -> {
                val guestUserId = payload?.get("user_id")?.jsonPrimitive?.content ?: return
                approveJoinInternal(guestUserId)
            }

            MessageTypes.REJECT_JOIN -> {
                val guestUserId = payload?.get("user_id")?.jsonPrimitive?.content ?: return
                val reason = payload["reason"]?.jsonPrimitive?.content ?: "Ditolak oleh tuan rumah"
                val pending = pendingJoins.remove(guestUserId)
                if (pending != null && pending.conn.isOpen) {
                    val rej = json.encodeToJsonElement(
                        JoinRejectedPayload.serializer(),
                        JoinRejectedPayload(reason)
                    )
                    pending.conn.send(buildEnvelope(MessageTypes.JOIN_REJECTED, rej))
                }
            }

            MessageTypes.LEAVE_ROOM -> {
                conn.close(1000, "User left room")
            }

            MessageTypes.PLAYBACK_ACTION -> {
                if (payload == null) return
                val actionPayload = json.decodeFromJsonElement(PlaybackActionPayload.serializer(), payload)

                // Update server room state
                when (actionPayload.action) {
                    PlaybackActions.PLAY -> {
                        isPlaying = true
                        actionPayload.position?.let { position = it }
                        lastUpdate = System.currentTimeMillis()
                    }
                    PlaybackActions.PAUSE -> {
                        isPlaying = false
                        actionPayload.position?.let { position = it }
                        lastUpdate = System.currentTimeMillis()
                    }
                    PlaybackActions.SEEK -> {
                        actionPayload.position?.let { position = it }
                        lastUpdate = System.currentTimeMillis()
                    }
                    PlaybackActions.CHANGE_TRACK -> {
                        currentTrack = actionPayload.trackInfo
                        isPlaying = false
                        position = 0L
                        lastUpdate = System.currentTimeMillis()

                        // Reset buffer tracking for all users
                        bufferingUsers.clear()
                        bufferingUsers.addAll(sessions.values.map { it.userId })
                    }
                    PlaybackActions.QUEUE_ADD -> {
                        actionPayload.trackInfo?.let { ti ->
                            if (actionPayload.insertNext == true) {
                                queue.add(0, ti)
                            } else {
                                queue.add(ti)
                            }
                        }
                    }
                    PlaybackActions.QUEUE_REMOVE -> {
                        actionPayload.trackId?.let { tid ->
                            queue.removeIf { it.id == tid }
                        }
                    }
                    PlaybackActions.QUEUE_CLEAR -> {
                        queue.clear()
                    }
                    PlaybackActions.SYNC_QUEUE -> {
                        actionPayload.queue?.let { q ->
                            queue.clear()
                            queue.addAll(q)
                        }
                    }
                    PlaybackActions.SET_VOLUME -> {
                        actionPayload.volume?.let { volume = it.coerceIn(0f, 1f) }
                    }
                }

                // Broadcast sync_playback with server_time to all other clients
                val syncedPayload = actionPayload.copy(serverTime = System.currentTimeMillis())
                val syncMsg = buildEnvelope(
                    MessageTypes.SYNC_PLAYBACK,
                    json.encodeToJsonElement(PlaybackActionPayload.serializer(), syncedPayload)
                )
                broadcastExcept(conn, syncMsg)
            }

            MessageTypes.BUFFER_READY -> {
                val tid = payload?.get("track_id")?.jsonPrimitive?.content ?: ""
                session?.let { bufferingUsers.remove(it.userId) }

                if (bufferingUsers.isEmpty()) {
                    val completeMsg = buildEnvelope(
                        MessageTypes.BUFFER_COMPLETE,
                        json.encodeToJsonElement(BufferCompletePayload.serializer(), BufferCompletePayload(tid))
                    )
                    broadcastToAll(completeMsg)
                } else {
                    val waitMsg = buildEnvelope(
                        MessageTypes.BUFFER_WAIT,
                        json.encodeToJsonElement(
                            BufferWaitPayload.serializer(),
                            BufferWaitPayload(tid, bufferingUsers.toList())
                        )
                    )
                    broadcastToAll(waitMsg)
                }
            }

            MessageTypes.REQUEST_SYNC -> {
                val syncState = SyncStatePayload(
                    currentTrack = currentTrack,
                    isPlaying = isPlaying,
                    position = position,
                    lastUpdate = lastUpdate,
                    queue = queue.toList(),
                    volume = volume
                )
                conn.send(
                    buildEnvelope(
                        MessageTypes.SYNC_STATE,
                        json.encodeToJsonElement(SyncStatePayload.serializer(), syncState)
                    )
                )
            }

            MessageTypes.CHAT -> {
                val msgText = payload?.get("message")?.jsonPrimitive?.content ?: return
                if (session == null) return
                val chatMsg = ChatMessagePayload(
                    userId = session.userId,
                    username = session.username,
                    message = msgText,
                    timestamp = System.currentTimeMillis()
                )
                val envelope = buildEnvelope(
                    MessageTypes.CHAT,
                    json.encodeToJsonElement(ChatMessagePayload.serializer(), chatMsg)
                )
                broadcastToAll(envelope)
            }

            MessageTypes.SUGGEST_TRACK -> {
                if (session == null || payload == null) return
                val trackInfo = json.decodeFromJsonElement(TrackInfo.serializer(), payload["track_info"]!!)
                val sugId = "sug_" + UUID.randomUUID().toString().take(8)
                pendingSuggestions[sugId] = trackInfo

                val sugPayload = SuggestionReceivedPayload(
                    suggestionId = sugId,
                    fromUserId = session.userId,
                    fromUsername = session.username,
                    trackInfo = trackInfo
                )
                val hConn = hostConn
                if (hConn != null && hConn.isOpen) {
                    hConn.send(
                        buildEnvelope(
                            MessageTypes.SUGGESTION_RECEIVED,
                            json.encodeToJsonElement(SuggestionReceivedPayload.serializer(), sugPayload)
                        )
                    )
                }
            }

            MessageTypes.APPROVE_SUGGESTION -> {
                val sugId = payload?.get("suggestion_id")?.jsonPrimitive?.content ?: return
                val ti = pendingSuggestions.remove(sugId) ?: return
                val approved = SuggestionApprovedPayload(sugId, ti)
                broadcastToAll(
                    buildEnvelope(
                        MessageTypes.SUGGESTION_APPROVED,
                        json.encodeToJsonElement(SuggestionApprovedPayload.serializer(), approved)
                    )
                )
            }

            MessageTypes.REJECT_SUGGESTION -> {
                val sugId = payload?.get("suggestion_id")?.jsonPrimitive?.content ?: return
                val reason = payload["reason"]?.jsonPrimitive?.content ?: "Ditolak"
                pendingSuggestions.remove(sugId)
                val rejected = SuggestionRejectedPayload(sugId, reason)
                broadcastToAll(
                    buildEnvelope(
                        MessageTypes.SUGGESTION_REJECTED,
                        json.encodeToJsonElement(SuggestionRejectedPayload.serializer(), rejected)
                    )
                )
            }

            MessageTypes.KICK_USER -> {
                val targetUserId = payload?.get("user_id")?.jsonPrimitive?.content ?: return
                val reason = payload["reason"]?.jsonPrimitive?.content ?: "Dikeluarkan oleh tuan rumah"

                val targetEntry = sessions.entries.firstOrNull { it.value.userId == targetUserId }
                if (targetEntry != null) {
                    val kickedMsg = buildEnvelope(
                        MessageTypes.KICKED,
                        json.encodeToJsonElement(KickedPayload.serializer(), KickedPayload(reason))
                    )
                    targetEntry.key.send(kickedMsg)
                    targetEntry.key.close(1000, reason)
                }
            }

            MessageTypes.TRANSFER_HOST -> {
                val newHostId = payload?.get("new_host_id")?.jsonPrimitive?.content ?: return
                val targetEntry = sessions.entries.firstOrNull { it.value.userId == newHostId } ?: return

                sessions.values.forEach { it.isHost = false }
                targetEntry.value.isHost = true
                hostId = newHostId
                hostConn = targetEntry.key

                val hostChangedMsg = buildEnvelope(
                    MessageTypes.HOST_CHANGED,
                    json.encodeToJsonElement(
                        HostChangedPayload.serializer(),
                        HostChangedPayload(newHostId, targetEntry.value.username)
                    )
                )
                broadcastToAll(hostChangedMsg)
            }

            MessageTypes.RECONNECT -> {
                val token = payload?.get("session_token")?.jsonPrimitive?.content ?: return
                val existing = sessions.values.firstOrNull { it.sessionToken == token }
                if (existing != null) {
                    sessions[conn] = existing
                    val reconnectedPayload = ReconnectedPayload(
                        roomCode = roomCode,
                        userId = existing.userId,
                        state = buildCurrentRoomState(),
                        isHost = existing.isHost
                    )
                    conn.send(
                        buildEnvelope(
                            MessageTypes.RECONNECTED,
                            json.encodeToJsonElement(ReconnectedPayload.serializer(), reconnectedPayload)
                        )
                    )
                    broadcastExcept(
                        conn,
                        buildEnvelope(
                            MessageTypes.USER_RECONNECTED,
                            json.encodeToJsonElement(
                                UserReconnectedPayload.serializer(),
                                UserReconnectedPayload(existing.userId, existing.username)
                            )
                        )
                    )
                }
            }

            MessageTypes.PING -> {
                conn.send(buildEnvelope(MessageTypes.PONG, null))
            }
        }
    }

    private fun approveJoinInternal(guestUserId: String) {
        val pending = pendingJoins.remove(guestUserId) ?: return
        if (!pending.conn.isOpen) return

        val guestSessionToken = "sess_" + UUID.randomUUID().toString().replace("-", "")
        val guestSession = UserSession(
            userId = pending.userId,
            username = pending.username,
            isHost = false,
            sessionToken = guestSessionToken
        )
        sessions[pending.conn] = guestSession

        // Send join_approved to guest with full RoomState snapshot
        val approvedPayload = JoinApprovedPayload(
            roomCode = roomCode,
            userId = pending.userId,
            sessionToken = guestSessionToken,
            state = buildCurrentRoomState()
        )
        pending.conn.send(
            buildEnvelope(
                MessageTypes.JOIN_APPROVED,
                json.encodeToJsonElement(JoinApprovedPayload.serializer(), approvedPayload)
            )
        )

        // Broadcast user_joined to other room members
        val userJoinedPayload = UserJoinedPayload(pending.userId, pending.username)
        val userJoinedMsg = buildEnvelope(
            MessageTypes.USER_JOINED,
            json.encodeToJsonElement(UserJoinedPayload.serializer(), userJoinedPayload)
        )
        broadcastExcept(pending.conn, userJoinedMsg)
        Timber.tag(TAG).i("Guest %s joined room %s", pending.username, roomCode)
    }

    private fun buildCurrentRoomState(): RoomState {
        val activeUsers = sessions.values.map { session ->
            UserInfo(
                userId = session.userId,
                username = session.username,
                isHost = session.isHost,
                isConnected = true
            )
        }
        return RoomState(
            roomCode = roomCode,
            hostId = hostId ?: "",
            users = activeUsers,
            currentTrack = currentTrack,
            isPlaying = isPlaying,
            position = position,
            lastUpdate = lastUpdate,
            volume = volume,
            queue = queue.toList()
        )
    }

    private fun broadcastToAll(message: String) {
        broadcast(message)
    }

    private fun broadcastExcept(excludeConn: WebSocket, message: String) {
        connections.forEach { c ->
            if (c != excludeConn && c.isOpen) {
                try {
                    c.send(message)
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "Failed to send to client")
                }
            }
        }
    }

    private fun buildEnvelope(type: String, payload: kotlinx.serialization.json.JsonElement?): String {
        val obj = buildJsonObject {
            put("type", type)
            if (payload != null) {
                put("payload", payload)
            }
        }
        return json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), obj)
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars.random() }.joinToString("")
    }
}
