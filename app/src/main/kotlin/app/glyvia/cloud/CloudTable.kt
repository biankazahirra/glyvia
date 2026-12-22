package app.glyvia.cloud

enum class CloudTable(
  val tableName: String,
  val conflictColumns: String,
  val ignoreDuplicates: Boolean,
  val uploadOrder: Int,
) {
  PENS("pens", "id", ignoreDuplicates = false, uploadOrder = 0),
  METER_READINGS("meter_readings", "owner_id,meter_serial,sequence_number,meter_time", ignoreDuplicates = true, uploadOrder = 1),
  MANUAL_READINGS("manual_readings", "id", ignoreDuplicates = false, uploadOrder = 2),
  INSULIN_DOSES("insulin_doses", "id", ignoreDuplicates = false, uploadOrder = 3),
  EVENTS("events", "id", ignoreDuplicates = false, uploadOrder = 4),
  TARGETS("targets", "id", ignoreDuplicates = false, uploadOrder = 5);

  companion object {
    fun fromEntityType(entityType: String): CloudTable? = entries.firstOrNull { it.tableName == entityType }
  }
}
