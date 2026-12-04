package dev.bluehouse.enablevolte

import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Export files of earlier versions must keep importing; nothing in them may be lost. */
class SettingsJsonTest {
    private val commonFields =
        """
        "voLTEEnabled": true, "voNREnabled": true, "crossSIMEnabled": false,
        "voWiFiEnabled": true, "voWiFiEnabledWhileRoaming": false, "showIMSinSIMInfo": true,
        "allowAddingAPNs": false, "showVoWifiMode": true, "showVoWifiRoamingMode": false,
        "wfcSpnFormatIndex": 3, "showVoWifiIcon": true, "alwaysDataRATIcon": false,
        "supportWfcWifiOnly": false, "vtEnabled": true, "ssOverUtEnabled": false,
        "ssOverCDMAEnabled": false, "show4GForLteEnabled": false,
        "hideEnhancedDataIconEnabled": false, "is4GPlusEnabled": true
        """.trimIndent()

    @Test
    fun `1_3 file without the newer fields imports with safe defaults`() {
        val json = """{"version": "1.3.4", "app": "pixel-ims", "slots": [{"slotIndex": 0, $commonFields, "userAgent": ""}]}"""
        val (slot, settings) = parseSettingsJson(json).single()
        assertEquals(0, slot)
        assertTrue(settings.voLTEEnabled)
        assertFalse(settings.persistentVoLTE)
        assertFalse(settings.nrSAEnabled)
        assertTrue(settings.preferWifiCallingByDefault)
        assertNull(settings.ussdOverIms)
        assertNull(settings.smsOverIms)
        assertEquals(3, settings.wfcSpnFormatIndex)
    }

    @Test
    fun `2_0_0 file keeps persistent VoLTE and 5G SA`() {
        val json =
            """{"version": "2.0.0", "app": "pixel-ims", "slots": [
              {"slotIndex": 1, $commonFields, "persistentVoLTE": true, "nrSAEnabled": true, "userAgent": "UA"}]}"""
        val (slot, settings) = parseSettingsJson(json).single()
        assertEquals(1, slot)
        assertTrue(settings.persistentVoLTE)
        assertTrue(settings.nrSAEnabled)
        assertEquals("UA", settings.userAgent)
        assertTrue(settings.preferWifiCallingByDefault)
    }

    @Test
    fun `2_1 file with managed and unmanaged IMS extras`() {
        val json =
            """{"version": "2.1.1", "app": "pixel-ims", "slots": [
              {"slotIndex": 0, $commonFields, "persistentVoLTE": false, "nrSAEnabled": true, "userAgent": "",
               "preferWifiCallingByDefault": false, "ussdOverIms": true, "smsOverIms": null},
              {"slotIndex": 1, $commonFields, "persistentVoLTE": false, "nrSAEnabled": false, "userAgent": "",
               "preferWifiCallingByDefault": true, "ussdOverIms": false}]}"""
        val slots = parseSettingsJson(json).toMap()
        assertFalse(slots.getValue(0).preferWifiCallingByDefault)
        assertEquals(true, slots.getValue(0).ussdOverIms)
        assertNull(slots.getValue(0).smsOverIms)
        assertEquals(false, slots.getValue(1).ussdOverIms)
        assertNull(slots.getValue(1).smsOverIms)
    }

    @Test(expected = JSONException::class)
    fun `foreign file is rejected`() {
        parseSettingsJson("""{"app": "something-else", "slots": []}""")
    }

    @Test(expected = JSONException::class)
    fun `missing required field is rejected before anything is saved`() {
        parseSettingsJson("""{"app": "pixel-ims", "slots": [{"slotIndex": 0, "voLTEEnabled": true}]}""")
    }

    @Test
    fun `export round-trips and carries no SIM binding`() {
        val settings =
            parseSettingsJson(
                """{"app": "pixel-ims", "slots": [{"slotIndex": 0, $commonFields, "persistentVoLTE": true,
                   "nrSAEnabled": true, "userAgent": "x", "preferWifiCallingByDefault": false,
                   "ussdOverIms": null, "smsOverIms": true}]}""",
            ).single().second
        val exported = settingsToJson(listOf(0 to settings, 1 to settings.copy(voLTEEnabled = false)), "2.2.0")
        val back = parseSettingsJson(exported).toMap()
        assertEquals(settings, back.getValue(0))
        assertEquals(settings.copy(voLTEEnabled = false), back.getValue(1))

        val root = JSONObject(exported)
        assertEquals("2.2.0", root.getString("version"))
        val slot = root.getJSONArray("slots").getJSONObject(0)
        val keys = slot.keys().asSequence().toList()
        assertEquals(26, keys.size)
        assertFalse(keys.any { it == "sim" || it.contains("identity", ignoreCase = true) || it.contains("iccid", ignoreCase = true) })
        assertTrue(slot.isNull("ussdOverIms"))
    }
}
