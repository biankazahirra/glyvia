import assert from "node:assert/strict";
import test from "node:test";
import {
  buildFcmData,
  clampVeryHigh,
  decideAlert,
  notificationText,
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

test("low meter reading maps to alert", () => {
  const result = decideAlert("meter_readings", meter({ mg_dl: 65 }), 250, NOW);
  assert.equal(result.skip, false);
  if (!result.skip) {
    assert.equal(result.level, "low");
    assert.equal(result.readingKind, "meter");
  }
});

test("meter LOW status alerts even without numeric value", () => {
  const result = decideAlert("meter_readings", meter({ mg_dl: null, status: "lo" }), 250, NOW);
  assert.equal(result.skip, false);
  if (!result.skip) assert.equal(result.level, "low");
});

test("very high uses configured threshold and HI status", () => {
  const over = decideAlert("meter_readings", meter({ mg_dl: 251 }), 250, NOW);
  assert.equal(over.skip, false);
  if (!over.skip) assert.equal(over.level, "very_high");

  const atLimit = decideAlert("meter_readings", meter({ mg_dl: 250 }), 250, NOW);
  assert.equal(atLimit.skip, true);

  const hi = decideAlert("meter_readings", meter({ mg_dl: null, status: "hi" }), 250, NOW);
  assert.equal(hi.skip, false);
  if (!hi.skip) assert.equal(hi.level, "very_high");
});

test("control, voided and normal readings are skipped", () => {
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
  assert.equal(decideAlert("meter_readings", meter({ mg_dl: 120 }), 250, NOW).skip, true);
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

test("notification text contains no glucose value", () => {
  for (const level of ["low", "very_high"] as const) {
    const text = notificationText(level);
    assert.equal(/\d/.test(text.title), false);
    assert.equal(/\d/.test(text.body), false);
  }
});

test("fcm data is string-only and carries reading id", () => {
  const decision = decideAlert("meter_readings", meter({ mg_dl: 60 }), 250, NOW);
  assert.equal(decision.skip, false);
  if (!decision.skip) {
    const data = buildFcmData(decision);
    assert.equal(data.type, "glyvia_alert");
    assert.equal(data.reading_id, decision.readingId);
    assert.equal(data.level, "low");
    assert.ok(Object.values(data).every((value) => typeof value === "string"));
  }
});
