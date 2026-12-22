package app.glyvia.cloud

import app.glyvia.data.PenEntity
import app.glyvia.data.TargetEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudMergeTest {
  private fun pen(id: String, name: String, kind: String, active: Boolean, updatedAt: Long = 1) =
    PenEntity(id = id, createdAt = 1, updatedAt = updatedAt, name = name, kind = kind, step = 1.0, active = active)

  private fun target(id: String, from: Int, to: Int, low: Int = 80, high: Int = 130, updatedAt: Long = 1) =
    TargetEntity(id = id, createdAt = 1, updatedAt = updatedAt, timeFrom = from, timeTo = to, low = low, high = high)

  @Test
  fun remapsLocalSeedPensAndTargetsToRemoteIds() {
    val localPens = listOf(
      pen("lp1", "Levemir", "BASAL", true),
      pen("lp2", "Sansulin Log-G", "BASAL", false),
      pen("lp3", "Sansulin Rapid", "BOLUS", true),
    )
    val remotePens = listOf(
      pen("rp1", "Levemir", "BASAL", true),
      pen("rp2", "Sansulin Log-G", "BASAL", false),
      pen("rp3", "Sansulin Rapid", "BOLUS", true),
    )
    val localTargets = listOf(
      target("lt1", 0, 420),
      target("lt2", 420, 660),
      target("lt3", 660, 1320, high = 180),
      target("lt4", 1320, 1440),
    )
    val remoteTargets = listOf(
      target("rt1", 0, 420),
      target("rt2", 420, 660),
      target("rt3", 660, 1320, high = 180),
      target("rt4", 1320, 1440),
    )

    val plan = CloudMerge.plan(localPens, localTargets, remotePens, remoteTargets)

    assertEquals(mapOf("lp1" to "rp1", "lp2" to "rp2", "lp3" to "rp3"), plan.penIdRemap)
    assertEquals(mapOf("lt1" to "rt1", "lt2" to "rt2", "lt3" to "rt3", "lt4" to "rt4"), plan.targetIdRemap)
    assertTrue(plan.penUpserts.isEmpty())
    assertTrue(plan.targetUpserts.isEmpty())
  }

  @Test
  fun keepsNewerLocalPenOnRemoteId() {
    val local = pen("lp1", "Levemir", "BASAL", true, updatedAt = 20)
    val remote = pen("rp1", "Levemir", "BASAL", true, updatedAt = 10)

    val plan = CloudMerge.plan(listOf(local), emptyList(), listOf(remote), emptyList())

    assertEquals(mapOf("lp1" to "rp1"), plan.penIdRemap)
    assertEquals(1, plan.penUpserts.size)
    assertEquals("rp1", plan.penUpserts.single().id)
    assertEquals(20L, plan.penUpserts.single().updatedAt)
  }

  @Test
  fun keepsNewerLocalTargetOnRemoteId() {
    val local = target("lt1", 0, 420, low = 85, updatedAt = 20)
    val remote = target("rt1", 0, 420, low = 80, updatedAt = 10)

    val plan = CloudMerge.plan(emptyList(), listOf(local), emptyList(), listOf(remote))

    assertEquals(mapOf("lt1" to "rt1"), plan.targetIdRemap)
    assertEquals(1, plan.targetUpserts.size)
    assertEquals("rt1", plan.targetUpserts.single().id)
    assertEquals(85, plan.targetUpserts.single().low)
  }

  @Test
  fun leavesRowsWithSameIdsUntouched() {
    val local = pen("same", "Levemir", "BASAL", true, updatedAt = 1)
    val remote = pen("same", "Levemir", "BASAL", true, updatedAt = 2)
    val localTarget = target("same-t", 0, 420, updatedAt = 1)
    val remoteTarget = target("same-t", 0, 420, updatedAt = 2)

    val plan = CloudMerge.plan(listOf(local), listOf(localTarget), listOf(remote), listOf(remoteTarget))

    assertTrue(plan.penIdRemap.isEmpty())
    assertTrue(plan.targetIdRemap.isEmpty())
    assertTrue(plan.penUpserts.isEmpty())
    assertTrue(plan.targetUpserts.isEmpty())
  }
}
