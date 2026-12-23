export const LOW_THRESHOLD = 70;
export const DEFAULT_VERY_HIGH = 250;
export const STALE_AFTER_MS = 30 * 60 * 1000;

export type AlertLevel = "low" | "normal" | "very_high";
export type AlertTable = "meter_readings" | "manual_readings";
export type ReadingStatus = "ok" | "lo" | "hi";

export type AlertDecision =
  | { skip: true; reason: string }
  | {
    skip: false;
    level: AlertLevel;
    readingId: string;
    readingKind: "meter" | "manual";
    ownerId: string;
    eventAt: number;
    mgDl: number | null;
    status: ReadingStatus;
  };

export function decideAlert(
  table: unknown,
  record: unknown,
  veryHigh: number,
  nowMillis: number,
): AlertDecision {
  if (table !== "meter_readings" && table !== "manual_readings") {
    return { skip: true, reason: "unsupported_table" };
  }
  if (record === null || typeof record !== "object") {
    return { skip: true, reason: "invalid_record" };
  }
  const row = record as Record<string, unknown>;
  const readingId = stringValue(row.id);
  const ownerId = stringValue(row.owner_id);
  if (!readingId || !ownerId) return { skip: true, reason: "invalid_record" };

  let mgDl: number | null = null;
  let eventAt = 0;
  let readingKind: "meter" | "manual" = "meter";
  let status: ReadingStatus = "ok";

  if (table === "manual_readings") {
    readingKind = "manual";
    if (row.voided_at !== null && row.voided_at !== undefined) {
      return { skip: true, reason: "voided" };
    }
    mgDl = finiteNumber(row.mg_dl);
    eventAt = finiteNumber(row.measured_at) ?? 0;
  } else {
    if (finiteNumber(row.sample_type) === 10) {
      return { skip: true, reason: "control" };
    }
    const rawStatus = stringValue(row.status)?.toLowerCase() ?? null;
    mgDl = finiteNumber(row.mg_dl);
    eventAt = finiteNumber(row.meter_time) ?? 0;
    if (rawStatus === "lo") status = "lo";
    else if (rawStatus === "hi") status = "hi";
    else if (rawStatus !== "ok") return { skip: true, reason: "unsupported_status" };
  }

  if (!Number.isFinite(eventAt) || eventAt <= 0) {
    return { skip: true, reason: "invalid_time" };
  }
  if (nowMillis - eventAt > STALE_AFTER_MS) {
    return { skip: true, reason: "stale" };
  }

  let level: AlertLevel;
  if (status === "lo") level = "low";
  else if (status === "hi") level = "very_high";
  else {
    if (mgDl === null || mgDl <= 0) return { skip: true, reason: "invalid_value" };
    if (mgDl < LOW_THRESHOLD) level = "low";
    else if (mgDl > clampVeryHigh(veryHigh)) level = "very_high";
    else level = "normal";
  }

  return { skip: false, level, readingId, readingKind, ownerId, eventAt, mgDl, status };
}

export function clampVeryHigh(value: unknown): number {
  const parsed = finiteNumber(value);
  if (parsed === null) return DEFAULT_VERY_HIGH;
  if (parsed < 100 || parsed > 600) return DEFAULT_VERY_HIGH;
  return Math.trunc(parsed);
}

export function buildFcmData(decision: Extract<AlertDecision, { skip: false }>): Record<string, string> {
  const data: Record<string, string> = {
    type: "glyvia_alert",
    reading_id: decision.readingId,
    level: decision.level,
    source: decision.readingKind,
    status: decision.status,
    reading_at: String(Math.trunc(decision.eventAt)),
  };
  if (decision.mgDl !== null) data.mg_dl = String(decision.mgDl);
  return data;
}

function stringValue(value: unknown): string | null {
  return typeof value === "string" && value.length > 0 ? value : null;
}

function finiteNumber(value: unknown): number | null {
  if (typeof value === "number" && Number.isFinite(value)) return value;
  if (typeof value === "string" && value.trim() !== "") {
    const parsed = Number(value);
    if (Number.isFinite(parsed)) return parsed;
  }
  return null;
}
