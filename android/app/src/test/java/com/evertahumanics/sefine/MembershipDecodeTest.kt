package com.evertahumanics.sefine

import com.evertahumanics.sefine.core.data.MembershipRow
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * The session bootstrap selects `organization:organizations(...)` as an embedded
 * resource. If that shape stops decoding, `loadSession()` throws, the ViewModel
 * swallows it, and the app silently falls back to the login screen — a failure
 * that is invisible in the UI. This pins the real server payload.
 */
class MembershipDecodeTest {

    private val json = Json { ignoreUnknownKeys = true }

    /** Captured verbatim from `GET /rest/v1/organization_members?select=id,organization_id,role,organization:organizations(...)`. */
    private val payload = """
        [{"id":"a4b4e865-db72-4606-9124-ddcbe2a0b387",
          "organization_id":"b598ea57-e411-46dd-b489-2975f30df73d",
          "role":"owner",
          "organization":{"id": "b598ea57-e411-46dd-b489-2975f30df73d",
                          "name": "Personal",
                          "slug": "personal-1271",
                          "invite_code": "2cac709e",
                          "base_currency": "IDR"}}]
    """.trimIndent()

    @Test
    fun `decodes embedded organization`() {
        val rows = json.decodeFromString<List<MembershipRow>>(payload)

        assertEquals(1, rows.size)
        val row = rows.first()
        assertEquals("owner", row.role)
        assertEquals("b598ea57-e411-46dd-b489-2975f30df73d", row.organizationId)

        val org = row.organization
        assertNotNull("organization must be decoded, not null", org)
        assertEquals("Personal", org!!.name)
        assertEquals("personal-1271", org.slug)
        assertEquals("IDR", org.baseCurrency)
        assertEquals("2cac709e", org.inviteCode)
    }

    @Test
    fun `active membership resolves org name`() {
        val rows = json.decodeFromString<List<MembershipRow>>(payload)
        val activeOrgId = "b598ea57-e411-46dd-b489-2975f30df73d"
        val active = rows.firstOrNull { it.organizationId == activeOrgId }

        assertNotNull(active)
        assertEquals("Personal", active!!.organization?.name)
        assertEquals("IDR", active.organization?.baseCurrency)
    }
}
