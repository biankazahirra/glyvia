package app.glyvia.domain

import app.glyvia.ble.ReadingStatus

object LowFlowRules {
  const val THRESHOLD_MG_DL = 70
  const val RECHECK_MINUTES = 15
  const val FAST_CARBS_GRAMS = 15

  const val EMERGENCY_TEXT =
    "If the person cannot swallow or is unconscious, give nothing by mouth. Use glucagon and call emergency services."

  fun isLow(mgDl: Int?, status: ReadingStatus): Boolean =
    status == ReadingStatus.LOW || (mgDl != null && mgDl < THRESHOLD_MG_DL)

  fun shouldStartFlow(entry: GlucoseEntry?): Boolean =
    entry != null && !entry.isControl && entry.isLow

  fun stillLow(entry: GlucoseEntry?): Boolean = shouldStartFlow(entry)
}
