import assert from "node:assert/strict";
import test from "node:test";
import {
  buildFcmData,
  clampVeryHigh,
  decideAlert,
  STALE_AFTER_MS,
} from "../functions/notify-alert/logic.ts";

const NOW = 1_000_000_000_000;
const owner = "00000000-0000-0000-0000-000000000001";

function meter(overrides: Record<string, unknown> = {}) {
  return {
    id: "10000000-0000-0000-0000-000000000001",
    owner_id: owner,
    meter_time: NOW - 60_000,
    mg_dl: 120,
    status: "ok",
    sample_type: 0,
    ...overrides,
  };
}

test("low meter reading maps to low alert", () => {
  const result = decideAlert("meter_readings", meter({ mg_dl: 65 }), 250, NOW);
  assert.equal(result.skip, false);
  if (!result.skip) {
    assert.equal(result.level, "low");
    assert.equal(result.readingKind, "meter");
    assert.equal(result.mgDl, 65);
  }
});

test("meter LOW status alerts even without numeric value", () => {
  const result = decideAlert("meter_readings", meter({ mg_dl: null, status: "lo" }), 250, NOW);
  assert.equal(result.skip, false);
  if (!result.skip) {
    assert.equal(result.level, "low");
    assert.equal(result.status, "lo");
    assert.equal(result.mgDl, null);
  }
});

test("very high uses configured threshold and HI status", () => {
  const over = decideAlert("meter_readings", meter({ mg_dl: 251 }), 250, NOW);
  assert.equal(over.skip, false);
  if (!over.skip) assert.equal(over.level, "very_high");

  const atLimit = decideAlert("meter_readings", meter({ mg_dl: 250 }), 250, NOW);
  assert.equal(atLimit.skip, false);
  if (!atLimit.skip) assert.equal(atLimit.level, "normal");

  const hi = decideAlert("meter_readings", meter({ mg_dl: null, status: "hi" }), 250, NOW);
  assert.equal(hi.skip, false);
  if (!hi.skip) {
    assert.equal(hi.level, "very_high");
    assert.equal(hi.status, "hi");
  }
});

test("normal meter and manual readings are notified", () => {
  const meterResult = decideAlert("meter_readings", meter({ mg_dl: 120 }), 250, NOW);
  assert.equal(meterResult.skip, false);
  if (!meterResult.skip) {
    assert.equal(meterResult.level, "normal");
    assert.equal(meterResult.mgDl, 120);
  }

  const manualResult = decideAlert("manual_readings", {
    id: "20000000-0000-0000-0000-000000000003",
    owner_id: owner,
    measured_at: NOW - 60_000,
    mg_dl: 130,
    voided_at: null,
  }, 250, NOW);
  assert.equal(manualResult.skip, false);
  if (!manualResult.skip) {
    assert.equal(manualResult.level, "normal");
    assert.equal(manualResult.readingKind, "manual");
    assert.equal(manualResult.mgDl, 130);
  }
});

test("control, voided and invalid readings are skipped", () => {
  assert.equal(decideAlert("meter_readings", meter({ sample_type: 10, mg_dl: 40 }), 250, NOW).skip, true);
  assert.equal(
    decideAlert("manual_readings", {
      id: "20000000-0000-0000-0000-000000000001",
      owner_id: owner,
      measured_at: NOW - 60_000,
      mg_dl: 50,
      voided_at: NOW,
    }, 250, NOW).skip,
    true,
  );
  const invalid = decideAlert("meter_readings", meter({ mg_dl: 0 }), 250, NOW);
  assert.equal(invalid.skip, true);
  if (invalid.skip) assert.equal(invalid.reason, "invalid_value");
});

test("manual reading alerts by measured_at", () => {
  const result = decideAlert("manual_readings", {
    id: "20000000-0000-0000-0000-000000000002",
    owner_id: owner,
    measured_at: NOW - 60_000,
    mg_dl: 65,
    voided_at: null,
  }, 250, NOW);
  assert.equal(result.skip, false);
  if (!result.skip) {
    assert.equal(result.level, "low");
    assert.equal(result.readingKind, "manual");
  }
});

test("backfill older than 30 minutes is skipped", () => {
  const stale = NOW - STALE_AFTER_MS - 1;
  const result = decideAlert("meter_readings", meter({ mg_dl: 50, meter_time: stale }), 250, NOW);
  assert.equal(result.skip, true);
  if (result.skip) assert.equal(result.reason, "stale");
});

test("threshold clamps invalid values to default", () => {
  assert.equal(clampVeryHigh(300), 300);
  assert.equal(clampVeryHigh("280"), 280);
  assert.equal(clampVeryHigh(50), 250);
  assert.equal(clampVeryHigh(900), 250);
  assert.equal(clampVeryHigh(null), 250);
});

test("fcm data carries value, source, status and reading time as strings", () => {
  const decision = decideAlert("meter_readings", meter({ mg_dl: 60 }), 250, NOW);
  assert.equal(decision.skip, false);
  if (!decision.skip) {
    const data = buildFcmData(decision);
    assert.equal(data.type, "glyvia_alert");
    assert.equal(data.reading_id, decision.readingId);
    assert.equal(data.level, "low");
    assert.equal(data.mg_dl, "60");
    assert.equal(data.source, "meter");
    assert.equal(data.status, "ok");
    assert.equal(data.reading_at, String(NOW - 60_000));
    assert.ok(Object.values(data).every((value) => typeof value === "string"));
  }
});

test("fcm data omits value for LOW status reading", () => {
  const decision = decideAlert("meter_readings", meter({ mg_dl: null, status: "lo" }), 250, NOW);
  assert.equal(decision.skip, false);
  if (!decision.skip) {
    const data = buildFcmData(decision);
    assert.equal(data.status, "lo");
    assert.equal("mg_dl" in data, false);
  }
});
