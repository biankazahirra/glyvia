package app.glyvia.ble

enum class RacpResponse(val code: Int) {
  SUCCESS(0x01),
  OPCODE_NOT_SUPPORTED(0x02),
  INVALID_OPERATOR(0x03),
  NO_RECORDS_FOUND(0x04),
  ABORT_UNSUCCESSFUL(0x05),
  PROCEDURE_NOT_COMPLETED(0x06),
  PROCEDURE_TIMED_OUT(0x07),
  UNKNOWN(-1);

  companion object {
    fun fromCode(code: Int): RacpResponse = entries.firstOrNull { it.code == code } ?: UNKNOWN
  }
}

sealed interface RacpIndication {
  data class Response(val requestOpcode: Int, val response: RacpResponse) : RacpIndication
  data class RecordCount(val count: Int) : RacpIndication
  data object Invalid : RacpIndication
}

object Racp {
  const val OPCODE_REPORT_RECORDS = 0x01
  const val OPCODE_NUMBER_OF_RECORDS_RESPONSE = 0x05
  const val OPCODE_RESPONSE_CODE = 0x06
  const val OPERATOR_ALL = 0x01
  const val OPERATOR_FROM_SEQUENCE = 0x03

  fun reportAll(): ByteArray = byteArrayOf(OPCODE_REPORT_RECORDS.toByte(), OPERATOR_ALL.toByte())

  // BLE.md documents the meter's form as 01 03 01 <N lo> <N hi>.
  fun reportFrom(sequence: Int): ByteArray = byteArrayOf(
    OPCODE_REPORT_RECORDS.toByte(),
    OPERATOR_FROM_SEQUENCE.toByte(),
    0x01,
    (sequence and 0xFF).toByte(),
    ((sequence ushr 8) and 0xFF).toByte(),
  )

  fun parseIndication(bytes: ByteArray): RacpIndication {
    if (bytes.isEmpty()) return RacpIndication.Invalid
    return when (bytes[0].toInt() and 0xFF) {
      OPCODE_NUMBER_OF_RECORDS_RESPONSE -> {
        if (bytes.size < 3) RacpIndication.Invalid
        else RacpIndication.RecordCount(
          (bytes[1].toInt() and 0xFF) or ((bytes[2].toInt() and 0xFF) shl 8),
        )
      }
      OPCODE_RESPONSE_CODE -> parseResponse(bytes)
      else -> RacpIndication.Invalid
    }
  }

  private fun parseResponse(bytes: ByteArray): RacpIndication {
    // BLE.md documents: 06 00 <request opcode> <response>.
    if (bytes.size >= 4 && (bytes[1].toInt() and 0xFF) == 0x00) {
      val requestOpcode = bytes[2].toInt() and 0xFF
      val code = bytes[3].toInt() and 0xFF
      return RacpIndication.Response(requestOpcode, RacpResponse.fromCode(code))
    }
    // Standard Glucose Service response form: 06 <request opcode> <response>.
    if (bytes.size >= 3) {
      val requestOpcode = bytes[1].toInt() and 0xFF
      val code = bytes[2].toInt() and 0xFF
      return RacpIndication.Response(requestOpcode, RacpResponse.fromCode(code))
    }
    return RacpIndication.Invalid
  }
}
