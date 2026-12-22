package app.glyvia.ble

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class GattServiceScannerTest {
  @Test
  fun formatsStandard16BitUuidsInShortForm() {
    val lines = formatScannedServices(
      listOf(
        ScannedService(
          uuid = UUID.fromString("00001808-0000-1000-8000-00805f9b34fb"),
          characteristics = listOf(
            ScannedCharacteristic(
              uuid = UUID.fromString("00002a18-0000-1000-8000-00805f9b34fb"),
              properties = listOf("READ", "NOTIFY"),
            ),
          ),
        ),
      ),
    )

    assertEquals(
      listOf(
        "Service 0x1808",
        "  0x2A18 [READ, NOTIFY]",
      ),
      lines,
    )
  }

  @Test
  fun keepsCustomUuidsInFullForm() {
    val custom = "12345678-1234-5678-1234-56789abcdef0"

    val lines = formatScannedServices(
      listOf(ScannedService(UUID.fromString(custom), emptyList())),
    )

    assertEquals(listOf("Service $custom"), lines)
  }

  @Test
  fun labelsKnownCharacteristicProperties() {
    val labels = propertyLabels(0x02 or 0x08 or 0x10 or 0x20)

    assertEquals(listOf("READ", "WRITE", "NOTIFY", "INDICATE"), labels)
  }
}
