package app.glyvia.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudTableTest {
  @Test
  fun meterReadingsUseInsertOnlyIgnoreDuplicates() {
    val table = CloudTable.METER_READINGS
    assertEquals("meter_readings", table.tableName)
    assertTrue(table.ignoreDuplicates)
    assertEquals("owner_id,meter_serial,sequence_number,meter_time", table.conflictColumns)
  }

  @Test
  fun mutableTablesUpsertById() {
    val mutable = listOf(
      CloudTable.PENS,
      CloudTable.MANUAL_READINGS,
      CloudTable.INSULIN_DOSES,
      CloudTable.EVENTS,
      CloudTable.TARGETS,
    )
    mutable.forEach { table ->
      assertFalse(table.tableName, table.ignoreDuplicates)
      assertEquals("id", table.conflictColumns)
    }
  }

  @Test
  fun uploadOrderPutsPensBeforeInsulinDoses() {
    val order = CloudTable.entries.sortedBy { it.uploadOrder }
    assertTrue(order.indexOf(CloudTable.PENS) < order.indexOf(CloudTable.INSULIN_DOSES))
  }

  @Test
  fun resolvesEntityTypesFromOutbox() {
    assertEquals(CloudTable.PENS, CloudTable.fromEntityType("pens"))
    assertEquals(CloudTable.EVENTS, CloudTable.fromEntityType("events"))
    assertNull(CloudTable.fromEntityType("unknown"))
  }
}
