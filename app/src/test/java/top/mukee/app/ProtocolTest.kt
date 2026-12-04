package top.mukee.app

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class ProtocolTest {
    @Test fun pluginCollectionsResolveNestedArrays() {
        val data=wireJson.parseToJsonElement("""{"groups":[{"items":[{"id":"a"}]},{"items":[{"id":"b"}]}]}""")
        assertEquals(listOf("a","b"),resolve(data,"groups.*.items.*.id").map{it.text()})
        assertTrue(resolve(data,"groups.*.missing").isEmpty())
    }
    @Test fun timestampsUseDeviceTimeZoneWithoutTruncatingYear() {
        val original=TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"))
            assertEquals("2026-11-30 12:30",displayTime("2026-11-30T04:30:00Z"))
        } finally { TimeZone.setDefault(original) }
    }
    @Test fun generatedTokensAcceptAdditionalResponseFields() {
        val raw="""{"device_id":"d","access_token":"a","refresh_token":"r","token_type":"Bearer","expires_in":900,"refresh_expires_in":2592000,"new_field":true}"""
        val tokens=wireJson.decodeFromString<top.mukee.app.generated.Tokens>(raw)
        assertEquals("d",tokens.device_id)
        assertEquals(900L,tokens.expires_in)
    }
}
