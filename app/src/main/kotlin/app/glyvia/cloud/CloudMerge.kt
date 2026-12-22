package app.glyvia.cloud

import app.glyvia.data.PenEntity
import app.glyvia.data.TargetEntity

object CloudMerge {
  data class Plan(
    val penIdRemap: Map<String, String>,
    val targetIdRemap: Map<String, String>,
    val penUpserts: List<PenEntity>,
    val targetUpserts: List<TargetEntity>,
  )

  fun plan(
    localPens: List<PenEntity>,
    localTargets: List<TargetEntity>,
    remotePens: List<PenEntity>,
    remoteTargets: List<TargetEntity>,
  ): Plan {
    val remotePenIds = remotePens.mapTo(mutableSetOf()) { it.id }
    val penRemap = linkedMapOf<String, String>()
    val penUpserts = mutableListOf<PenEntity>()
    for (local in localPens) {
      if (local.id in remotePenIds) continue
      val match = remotePens.firstOrNull { it.kind == local.kind && it.name.equals(local.name, ignoreCase = true) }
        ?: remotePens.filter { it.kind == local.kind && it.active == local.active }.singleOrNull()
        ?: remotePens.filter { it.kind == local.kind }.singleOrNull()
        ?: continue
      penRemap[local.id] = match.id
      if (local.updatedAt > match.updatedAt) {
        penUpserts += match.copy(
          name = local.name,
          step = local.step,
          active = local.active,
          activatedAt = local.activatedAt,
          archivedAt = local.archivedAt,
          discontinuedAt = local.discontinuedAt,
          updatedAt = local.updatedAt,
        )
      }
    }

    val remoteTargetIds = remoteTargets.mapTo(mutableSetOf()) { it.id }
    val targetRemap = linkedMapOf<String, String>()
    val targetUpserts = mutableListOf<TargetEntity>()
    for (local in localTargets) {
      if (local.id in remoteTargetIds) continue
      val match = remoteTargets.firstOrNull { it.timeFrom == local.timeFrom && it.timeTo == local.timeTo }
        ?: continue
      targetRemap[local.id] = match.id
      if (local.updatedAt > match.updatedAt) {
        targetUpserts += match.copy(low = local.low, high = local.high, updatedAt = local.updatedAt)
      }
    }

    return Plan(penRemap, targetRemap, penUpserts, targetUpserts)
  }
}
