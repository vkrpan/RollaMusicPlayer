package com.rolla.musicplayer.core.sync.api

import com.rolla.musicplayer.core.model.CustomTag
import com.rolla.musicplayer.core.model.CustomTagKind
import com.rolla.musicplayer.core.model.CustomTagListFile
import com.rolla.musicplayer.core.model.FileOp
import com.rolla.musicplayer.core.model.FileOpKind
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncWireTest {

    private val lists = CustomTagListFile(
        tags = listOf(CustomTag(CustomTagKind.TAG, 1, "Techno")),
        subTags = listOf(CustomTag(CustomTagKind.SUBTAG, 2, "set")),
    )

    // The sync answer of the API note, with one remap and one strip.
    private val syncAnswer =
        """{"revision":7,"tags":[{"id":1,"name":"Techno"},{"id":14,"name":"House"}],""" +
            """"subTags":[{"id":2,"name":"set"}],""" +
            """"counters":{"tag":15,"subTag":3},""" +
            """"fileOps":[{"kind":"tag","op":"remap","from":3,"to":14},{"kind":"subTag","op":"strip","from":2}]}"""

    private fun answerWithFileOp(op: String) =
        """{"revision":7,"tags":[],"subTags":[],"counters":{"tag":15,"subTag":3},"fileOps":[$op]}"""

    // --- encode ---

    @Test
    fun encodeSyncRequest_parsesBackToTheApiShape() {
        val text = SyncWire.encodeSyncRequest(SyncRequest(clientId = "c1", baseRevision = 0, lists = lists))
        val expected =
            """{"clientId":"c1","baseRevision":0,"tags":[{"id":1,"name":"Techno"}],"subTags":[{"id":2,"name":"set"}]}"""
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(text))
    }

    // Each entry's list decides its kind on the wire, as in the list file.
    @Test
    fun encodeSyncRequest_emptyLists_areEmptyArrays() {
        val text = SyncWire.encodeSyncRequest(SyncRequest("c1", 4, CustomTagListFile(emptyList(), emptyList())))
        val expected = """{"clientId":"c1","baseRevision":4,"tags":[],"subTags":[]}"""
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(text))
    }

    @Test
    fun encodePairingRequest_hasCodeDeviceNameAndKindRolla() {
        val text = SyncWire.encodePairingRequest(code = "123456", deviceName = "Motorola edge 70")
        val expected = """{"code":"123456","deviceName":"Motorola edge 70","kind":"rolla"}"""
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(text))
    }

    // --- decode the sync answer ---

    @Test
    fun decodeSyncResponse_apiAnswer_isTheMatchingResponse() {
        val expected = SyncResponse(
            revision = 7,
            lists = CustomTagListFile(
                tags = listOf(CustomTag(CustomTagKind.TAG, 1, "Techno"), CustomTag(CustomTagKind.TAG, 14, "House")),
                subTags = listOf(CustomTag(CustomTagKind.SUBTAG, 2, "set")),
            ),
            counters = SyncCounters(tag = 15, subTag = 3),
            fileOps = listOf(
                FileOp(CustomTagKind.TAG, FileOpKind.REMAP, from = 3, to = 14),
                FileOp(CustomTagKind.SUBTAG, FileOpKind.STRIP, from = 2, to = null),
            ),
        )
        assertEquals(expected, SyncWire.decodeSyncResponse(syncAnswer))
    }

    // YPS's counters are the last issued ID: a registry seeded from an empty list answers 0 for both.
    @Test
    fun decodeSyncResponse_zeroCountersOfAnEmptyRegistry_isAccepted() {
        val text = """{"revision":1,"tags":[],"subTags":[],"counters":{"tag":0,"subTag":0},"fileOps":[]}"""
        assertEquals(
            SyncResponse(1, CustomTagListFile(emptyList(), emptyList()), SyncCounters(0, 0), emptyList()),
            SyncWire.decodeSyncResponse(text),
        )
    }

    // Names are not validated here: phase B's import checks the lists whole.
    @Test
    fun decodeSyncResponse_namesAreKeptAsSent() {
        val text = """{"revision":1,"tags":[{"id":1,"name":" a "}],"subTags":[],""" +
            """"counters":{"tag":1,"subTag":0},"fileOps":[]}"""
        assertEquals(" a ", SyncWire.decodeSyncResponse(text)?.lists?.tags?.single()?.name)
    }

    @Test
    fun decodeSyncResponse_remapWithoutTo_isNull() =
        assertNull(SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"tag","op":"remap","from":3}""")))

    @Test
    fun decodeSyncResponse_stripWithTo_isNull() =
        assertNull(SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"tag","op":"strip","from":3,"to":4}""")))

    @Test
    fun decodeSyncResponse_unknownKind_isNull() =
        assertNull(SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"genre","op":"strip","from":3}""")))

    @Test
    fun decodeSyncResponse_unknownOp_isNull() =
        assertNull(SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"tag","op":"rename","from":3,"to":4}""")))

    @Test
    fun decodeSyncResponse_fileOpFromZero_isNull() =
        assertNull(SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"tag","op":"strip","from":0}""")))

    @Test
    fun decodeSyncResponse_fileOpFromAboveMax_isNull() =
        assertNull(SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"tag","op":"strip","from":1000000000}""")))

    @Test
    fun decodeSyncResponse_fileOpFromAtMax_isAccepted() = assertEquals(
        listOf(FileOp(CustomTagKind.TAG, FileOpKind.STRIP, 999_999_999, null)),
        SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"tag","op":"strip","from":999999999}"""))?.fileOps,
    )

    @Test
    fun decodeSyncResponse_remapToZero_isNull() =
        assertNull(SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"tag","op":"remap","from":3,"to":0}""")))

    @Test
    fun decodeSyncResponse_remapToAboveMax_isNull() = assertNull(
        SyncWire.decodeSyncResponse(answerWithFileOp("""{"kind":"tag","op":"remap","from":3,"to":1000000000}""")),
    )

    @Test
    fun decodeSyncResponse_listIdZero_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.replace(""""id":14""", """"id":0""")),
    )

    @Test
    fun decodeSyncResponse_listIdAboveMax_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.replace(""""id":14""", """"id":1000000000""")),
    )

    @Test
    fun decodeSyncResponse_counterAboveMax_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.replace(""""tag":15""", """"tag":1000000000""")),
    )

    @Test
    fun decodeSyncResponse_negativeCounter_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.replace(""""subTag":3""", """"subTag":-1""")),
    )

    @Test
    fun decodeSyncResponse_missingCounters_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.replace(""""counters":{"tag":15,"subTag":3},""", "")),
    )

    @Test
    fun decodeSyncResponse_missingFileOps_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.substringBefore(""","fileOps"""") + "}"),
    )

    @Test
    fun decodeSyncResponse_stringWhereANumberBelongs_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.replace(""""revision":7""", """"revision":"7"""")),
    )

    @Test
    fun decodeSyncResponse_stringIdInAList_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.replace(""""id":14""", """"id":"14"""")),
    )

    @Test
    fun decodeSyncResponse_numberWhereANameBelongs_isNull() = assertNull(
        SyncWire.decodeSyncResponse(syncAnswer.replace(""""name":"House"""", """"name":5""")),
    )

    @Test
    fun decodeSyncResponse_emptyArray_isNull() = assertNull(SyncWire.decodeSyncResponse("[]"))

    @Test
    fun decodeSyncResponse_emptyText_isNull() = assertNull(SyncWire.decodeSyncResponse(""))

    @Test
    fun decodeSyncResponse_html_isNull() = assertNull(SyncWire.decodeSyncResponse("<html><body>Hi</body></html>"))

    // --- the other answers ---

    @Test
    fun decodeRevision_apiAnswer() =
        assertEquals(
            RevisionResponse(3, true),
            SyncWire.decodeRevision("""{"revision":3,"localFileOpsPending":true}"""),
        )

    @Test
    fun decodeRevision_stringBoolean_isNull() =
        assertNull(SyncWire.decodeRevision("""{"revision":3,"localFileOpsPending":"true"}"""))

    @Test
    fun decodeRevision_missingPending_isNull() = assertNull(SyncWire.decodeRevision("""{"revision":3}"""))

    @Test
    fun decodeRevision_negative_isNull() =
        assertNull(SyncWire.decodeRevision("""{"revision":-1,"localFileOpsPending":false}"""))

    @Test
    fun decodeRevision_html_isNull() = assertNull(SyncWire.decodeRevision("<html>"))

    @Test
    fun decodePairing_apiAnswer() =
        assertEquals(PairingResponse("c1", "t"), SyncWire.decodePairing("""{"clientId":"c1","token":"t"}"""))

    @Test
    fun decodePairing_emptyToken_isNull() = assertNull(SyncWire.decodePairing("""{"clientId":"c1","token":""}"""))

    // The token goes into an Authorization header: a line break or a space in it is refused here.
    @Test
    fun decodePairing_tokenWithLineBreak_isNull() =
        assertNull(SyncWire.decodePairing("""{"clientId":"c1","token":"t\r\nX-Evil: 1"}"""))

    @Test
    fun decodePairing_tokenWithSpace_isNull() =
        assertNull(SyncWire.decodePairing("""{"clientId":"c1","token":"a b"}"""))

    @Test
    fun decodePairing_emptyClientId_isNull() = assertNull(SyncWire.decodePairing("""{"clientId":"","token":"t"}"""))

    @Test
    fun decodePairing_numericToken_isNull() = assertNull(SyncWire.decodePairing("""{"clientId":"c1","token":5}"""))

    // A result printed in a log or a test failure must not show the token.
    @Test
    fun pairingResponse_toString_hidesTheToken() {
        val text = ApiResult.Ok(PairingResponse("c1", "secret-token-value")).toString()
        assertFalse(text, text.contains("secret-token-value"))
        assertTrue(text, text.contains("c1"))
    }

    @Test
    fun errorMessage_errorBody() =
        assertEquals("registry not seeded", SyncWire.errorMessage("{\"error\":\"registry not seeded\"}"))

    @Test
    fun errorMessage_notJson_isNull() = assertNull(SyncWire.errorMessage("oops"))

    @Test
    fun errorMessage_nonStringError_isNull() = assertNull(SyncWire.errorMessage("""{"error":5}"""))

    // --- the endpoint ---

    @Test
    fun syncEndpoint_normalisedFingerprint_isAccepted() {
        val endpoint = SyncEndpoint("192.168.1.20", 47321, "ab".repeat(32))
        assertEquals("ab".repeat(32), endpoint.fingerprint)
    }

    @Test
    fun syncEndpoint_uppercaseFingerprint_isRejected() {
        assertThrows(IllegalArgumentException::class.java) { SyncEndpoint("192.168.1.20", 47321, "AB".repeat(32)) }
    }

    @Test
    fun syncEndpoint_portOutOfRange_isRejected() {
        assertThrows(IllegalArgumentException::class.java) { SyncEndpoint("192.168.1.20", 0, "ab".repeat(32)) }
        assertThrows(IllegalArgumentException::class.java) { SyncEndpoint("192.168.1.20", 65536, "ab".repeat(32)) }
    }

    // InetAddress.getByName("") is loopback: a blank host must never get that far.
    @Test
    fun syncEndpoint_blankHost_isRejected() {
        assertThrows(IllegalArgumentException::class.java) { SyncEndpoint(" ", 47321, "ab".repeat(32)) }
    }

    // An endpoint printed in a log line or a test failure must show neither the PC's address nor its fingerprint.
    @Test
    fun syncEndpoint_toString_hidesHostAndFingerprint() {
        val fingerprint = "ab".repeat(32)
        val text = SyncEndpoint("192.168.1.20", 47321, fingerprint).toString()
        assertFalse("toString shows the host", text.contains("192.168.1.20"))
        assertFalse("toString shows the fingerprint", text.contains(fingerprint))
        assertFalse("toString shows part of the fingerprint", text.contains("abab"))
        assertTrue("toString lacks the port", text.contains("47321"))
    }

    @Test
    fun syncEndpoint_toString_hidesAHostName() {
        val text = SyncEndpoint("yps-pc.lan", 47321, "ab".repeat(32)).toString()
        assertFalse("toString shows the host name", text.contains("yps-pc"))
    }

    @Test
    fun syncEndpoint_rejection_doesNotEchoTheValue() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            SyncEndpoint("192.168.1.20", 47321, "CD".repeat(32))
        }
        assertFalse(error.message.orEmpty().contains("CD"))
        assertTrue(error.message.orEmpty().isNotEmpty())
    }
}
