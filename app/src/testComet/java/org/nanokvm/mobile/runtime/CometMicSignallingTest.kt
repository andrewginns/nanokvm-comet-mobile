package org.nanokvm.mobile.runtime

import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.*
import org.junit.Test

class CometMicSignallingTest {
    private val signal = CometMicSignalling
    private val audio = "v=0\r\nm=audio 9 UDP/TLS/RTP/SAVPF 111\r\na=recvonly\r\n"
    private fun answer(sdp: String, type: String = "answer"): String {
        val body = buildJsonObject { put("type", type); put("sdp", sdp) }
        val encoded = Base64.getEncoder().encodeToString(body.toString().encodeToByteArray())
        return """{"type":"answer","sdp":"$encoded"}"""
    }

    @Test fun microphoneOnlyConfigAndBase64WrappedJsonOffer() {
        assertEquals(
            """{"type":"config","video":false,"speaker":false,"mic":true,"hid":false,"offerer":true}""",
            signal.CONFIG,
        )
        val sdp = audio.replace("recvonly", "sendonly")
        val frame = Json.parseToJsonElement(signal.offer(sdp)).jsonObject
        assertEquals("offer", frame.getValue("type").jsonPrimitive.content)
        val encoded = frame.getValue("sdp").jsonPrimitive.content
        val inner = Json.parseToJsonElement(Base64.getDecoder().decode(encoded).decodeToString()).jsonObject
        assertEquals("offer", inner.getValue("type").jsonPrimitive.content)
        assertEquals(sdp, inner.getValue("sdp").jsonPrimitive.content)
        assertEquals(audio, (signal.parse(answer(audio)) as CometMicSignalling.Answer).sdp)
    }

    @Test fun rejectsUnexpectedMediaAndBadAnswers() {
        for (message in listOf(
            answer(audio, "offer"), answer(audio.replace("recvonly", "sendrecv")),
            answer(audio.replace("audio 9", "audio 0")), answer(audio + "m=video 9 RTP/AVP 97\r\n"),
            answer(audio + audio), answer(audio.replace("audio", "video")),
            """{"type":"answer","sdp":"!"}""", """{"type":"error"}""",
            "x".repeat(signal.MAX_MESSAGE + 1),
        )) assertThrows(Exception::class.java) { signal.parse(message) }
    }

    @Test fun plainTrickleFramesUseTheOnlyAudioMediaLine() {
        val message = signal.parse(signal.candidate("candidate:fixture", "0", 0)) as CometMicSignalling.Candidate
        assertEquals("candidate:fixture", message.value)
        assertEquals("0", message.mid)
        assertEquals(0, message.index)
        assertThrows(IllegalArgumentException::class.java) {
            signal.parse(signal.candidate("candidate:fixture", "1", 1))
        }
        assertSame(CometMicSignalling.Ignore, signal.parse("""{"type":"server-ice-complete"}"""))
        assertSame(CometMicSignalling.Ignore, signal.parse("""{"type":"candidate","candidate":""}"""))
        assertEquals("""{"type":"client-ice-complete"}""", signal.COMPLETE)
    }
}
