package app.glyvia.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class RacpTest {
  @Test
  fun buildsReportAllCommand() {
    assertArrayEquals(byteArrayOf(0x01, 0x01), Racp.reportAll())
  }

  @Test
  fun buildsReportFromSequenceCommand() {
    assertArrayEquals(
      byteArrayOf(0x01, 0x03, 0x01, 0x34, 0x12),
      Racp.reportFrom(0x1234),
    )
  }

  @Test
  fun parsesDocumentedSuccessResponse() {
    val indication = Racp.parseIndication(byteArrayOf(0x06, 0x00, 0x01, 0x01))
    assertEquals(RacpIndication.Response(1, RacpResponse.SUCCESS), indication)
  }

  @Test
  fun parsesDocumentedNoRecordsResponse() {
    val indication = Racp.parseIndication(byteArrayOf(0x06, 0x00, 0x01, 0x04))
    assertEquals(RacpIndication.Response(1, RacpResponse.NO_RECORDS_FOUND), indication)
  }

  @Test
  fun parsesStandardThreeByteResponse() {
    val indication = Racp.parseIndication(byteArrayOf(0x06, 0x01, 0x01))
    assertEquals(RacpIndication.Response(1, RacpResponse.SUCCESS), indication)
  }

  @Test
  fun parsesRecordCount() {
    assertEquals(RacpIndication.RecordCount(0), Racp.parseIndication(byteArrayOf(0x05, 0x00, 0x00)))
    assertEquals(RacpIndication.RecordCount(258), Racp.parseIndication(byteArrayOf(0x05, 0x02, 0x01)))
  }

  @Test
  fun rejectsMalformedIndications() {
    assertEquals(RacpIndication.Invalid, Racp.parseIndication(byteArrayOf()))
    assertEquals(RacpIndication.Invalid, Racp.parseIndication(byteArrayOf(0x06, 0x01)))
    assertEquals(RacpIndication.Invalid, Racp.parseIndication(byteArrayOf(0x05, 0x00)))
    assertEquals(RacpIndication.Invalid, Racp.parseIndication(byteArrayOf(0x7F, 0x00)))
  }
}
