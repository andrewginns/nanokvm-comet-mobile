package org.nanokvm.mobile.runtime

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** GL-RM1 1.10.3 uses Base64 JSON descriptions and plain JSON trickle candidates on /pion/ws. */
internal enum class CometAudioRole(val answerDirection: String) {
    Microphone("a=recvonly"),
    Speaker("a=sendonly");

    val config: String get() = buildJsonObject {
        put("type", "config")
        put("video", false)
        put("speaker", this@CometAudioRole == Speaker)
        put("mic", this@CometAudioRole == Microphone)
        put("hid", false)
        put("offerer", true)
    }.toString()
}

internal object CometAudioSignalling {
    const val COMPLETE = """{"type":"client-ice-complete"}"""
    const val MAX_MESSAGE = 64 * 1024

    sealed interface Message
    class Answer(val sdp: String) : Message
    class Candidate(val value: String, val mid: String?, val index: Int) : Message
    data object Ignore : Message

    fun offer(sdp: String): String {
        val description = buildJsonObject {
            put("type", "offer")
            put("sdp", sdp)
        }
        return buildJsonObject {
            put("type", "offer")
            put("sdp", Base64.getEncoder().encodeToString(description.toString().encodeToByteArray()))
        }.toString()
    }

    fun candidate(value: String, mid: String?, index: Int): String = buildJsonObject {
        put("type", "candidate")
        put("candidate", value)
        put("sdpMid", mid)
        put("sdpMLineIndex", index)
    }.toString()

    fun parse(text: String, role: CometAudioRole): Message {
        require(text.length <= MAX_MESSAGE)
        val message = Json.parseToJsonElement(text) as? JsonObject ?: error("Invalid signal")
        return when (message.string("type")) {
            "answer" -> {
                val encoded = requireNotNull(message.string("sdp"))
                val body = Base64.getDecoder().decode(encoded).decodeToString(throwOnInvalidSequence = true)
                val description = Json.parseToJsonElement(body) as? JsonObject ?: error("Invalid answer")
                require(description.string("type") == "answer")
                val sdp = requireNotNull(description.string("sdp"))
                // Exactly one accepted audio section. A session-level direction alone cannot
                // authorize a different direction in the media section.
                val media = sdp.lineSequence().single { it.startsWith("m=") }
                require(media.startsWith("m=audio "))
                val port = media.substringAfter("m=audio ").substringBefore(' ').toIntOrNull()
                require(port != null && port in 1..65535)
                val direction = sdp.lineSequence().dropWhile { it != media }.single {
                    it == "a=sendonly" || it == "a=recvonly" || it == "a=inactive" || it == "a=sendrecv"
                }
                require(direction == role.answerDirection)
                Answer(sdp)
            }
            "candidate" -> {
                val value = message.string("candidate")?.takeIf { it.isNotEmpty() } ?: return Ignore
                val mid = message.string("sdpMid")
                val index = (message["sdpMLineIndex"] as? JsonPrimitive)?.intOrNull ?: 0
                require(value.length <= 4096 && (mid == null || mid.length <= 64) && index == 0)
                Candidate(value, mid, index)
            }
            "server-ice-complete" -> Ignore
            else -> error("Unexpected signal")
        }
    }

    private fun JsonObject.string(name: String): String? =
        (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.content
}
