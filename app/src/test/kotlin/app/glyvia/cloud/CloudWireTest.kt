package app.glyvia.cloud

import app.glyvia.data.EventEntity
import app.glyvia.data.InsulinDoseEntity
import app.glyvia.data.ManualReadingEntity
import app.glyvia.data.MeterReadingEntity
import app.glyvia.data.PenEntity
import app.glyvia.data.TargetEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudWireTest {
  private val owner = "11111111-1111-1111-1111-111111111111"

  @Test
  fun meterReadingRoundTripsWithCloudEnums() {
    val entity = MeterReadingEntity(
      id = "m1",
      createdAt = 10,
      updatedAt = 20,
      meterSerial = "SN1",
      sequenceNumber = 7,
      meterTime = 1000,
      timeOffsetMin = null,
      timezone = "Asia/Bangkok",
      mgDl = null,
      status = "HIGH",
      sampleType = 0,
      rawBytes = "AB",
      syncedAt = null,
    )

    val json = CloudWire.meterReadingToJson(entity, owner)

    assertEquals(owner, json.getString("owner_id"))
    assertEquals("hi", json.getString("status"))
    assertTrue(json.isNull("time_offset_min"))
    assertTrue(json.isNull("mg_dl"))
    assertEquals(entity, CloudWire.meterReadingFromJson(json))
  }

  @Test
  fun manualReadingRoundTrips() {
    val entity = ManualReadingEntity(
      id = "r1",
      createdAt = 1,
      updatedAt = 2,
      measuredAt = 500,
      mgDl = 111,
      voidedAt = 900,
    )

    val json = CloudWire.manualReadingToJson(entity, owner)

    assertEquals(owner, json.getString("owner_id"))
    assertEquals(900L, json.getLong("voided_at"))
    assertEquals(entity, CloudWire.manualReadingFromJson(json))
  }

  @Test
  fun penRoundTripsWithCloudKind() {
    val entity = PenEntity(
      id = "p1",
      createdAt = 1,
      updatedAt = 2,
      name = "Rapid",
      kind = "BOLUS",
      step = 0.5,
      active = true,
      activatedAt = 3,
      archivedAt = null,
      discontinuedAt = null,
    )

    val json = CloudWire.penToJson(entity, owner)

    assertEquals("bolus", json.getString("kind"))
    assertEquals(entity, CloudWire.penFromJson(json))
  }

  @Test
  fun insulinDoseRoundTripsWithCloudPurpose() {
    val entity = InsulinDoseEntity(
      id = "d1",
      createdAt = 1,
      updatedAt = 2,
      penId = "p1",
      units = 4.5,
      purpose = "CORRECTION",
      takenAt = 300,
      readingId = "m1",
      voidedAt = null,
    )

    val json = CloudWire.insulinDoseToJson(entity, owner)

    assertEquals("correction", json.getString("purpose"))
    assertEquals(entity, CloudWire.insulinDoseFromJson(json))
  }

  @Test
  fun eventRoundTripsWithNullableFields() {
    val entity = EventEntity(
      id = "e1",
      createdAt = 1,
      updatedAt = 2,
      type = "NOTE",
      value = null,
      unit = null,
      tags = "a,b",
      text = "hello",
      occurredAt = 400,
      readingId = null,
      shared = true,
      voidedAt = null,
    )

    val json = CloudWire.eventToJson(entity, owner)

    assertEquals("note", json.getString("type"))
    assertTrue(json.getBoolean("shared"))
    assertTrue(json.isNull("value"))
    assertTrue(json.isNull("reading_id"))
    assertEquals(entity, CloudWire.eventFromJson(json))
  }

  @Test
  fun targetRoundTrips() {
    val entity = TargetEntity(
      id = "t1",
      createdAt = 1,
      updatedAt = 2,
      timeFrom = 0,
      timeTo = 1440,
      low = 80,
      high = 180,
    )

    val json = CloudWire.targetToJson(entity, owner)

    assertEquals(owner, json.getString("owner_id"))
    assertFalse(json.has("unknown"))
    assertEquals(entity, CloudWire.targetFromJson(json))
  }
}
