package com.appvendor.core.network

import com.appvendor.feature_tables.data.remote.dto.TableDto
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

class GsonListParserTest {

    @Test
    fun `parses raw json array`() {
        val el = JsonParser.parseString("""[{"id":"1","tableNumber":"T1"}]""")
        val result = GsonListParser.parseList<TableDto>(el, "tables")
        assertEquals(1, result.size)
        assertEquals("T1", result[0].tableNumber)
    }

    @Test
    fun `parses wrapped json object with preferred key`() {
        val el = JsonParser.parseString("""{"occupancy":50,"tables":[{"id":"2","tableNumber":"T2"}]}""")
        val result = GsonListParser.parseList<TableDto>(el, "tables", "content")
        assertEquals(1, result.size)
        assertEquals("T2", result[0].tableNumber)
    }
}
