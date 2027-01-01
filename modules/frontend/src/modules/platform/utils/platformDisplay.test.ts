import { describe, expect, it } from "vitest";
import { SONRISA_DETAIL, period, status } from "../test/platformFixtures";
import { annullablePeriodId, coverageSegments, remainingLabel } from "./platformDisplay";

describe("coverageSegments", () => {
  it("prueba, pago, cortesía, gracia y solo lectura en orden, sin contar el anulado", () => {
    const segments = coverageSegments(SONRISA_DETAIL, "2027-01-06");

    expect(segments.map((s) => [s.kind, s.from, s.until])).toEqual([
      ["trial", "2026-10-15", "2026-11-13"],
      ["payment", "2026-11-14", "2026-12-13"],
      ["courtesy", "2026-12-14", "2026-12-28"],
      ["grace", "2026-12-29", "2027-01-04"],
      ["readOnly", "2027-01-05", "2027-01-06"],
    ]);
  });

  it("un pago registrado en solo lectura deja un hueco sin cobertura antes", () => {
    const detail = {
      ...SONRISA_DETAIL,
      status: status({ coveredUntil: "2027-02-09", readOnlyFrom: "2027-02-17" }),
      periods: [period({ id: 1, coversFrom: "2027-01-10", coversUntil: "2027-02-09" })],
    };

    const kinds = coverageSegments(detail, "2027-01-10").map((s) => s.kind);

    expect(kinds).toEqual(["trial", "gap", "payment", "grace"]);
  });
});

describe("annullablePeriodId / remainingLabel", () => {
  it("el anulable es el último sin anular", () => {
    expect(annullablePeriodId(SONRISA_DETAIL.periods)).toBe(31);
    expect(annullablePeriodId([])).toBeUndefined();
  });

  it.each([
    [16, "16 días"],
    [1, "1 día"],
    [0, "Último día"],
    [-7, "Vencida hace 7 días"],
  ])("%i → %s", (days, label) => {
    expect(remainingLabel(days)).toBe(label);
  });
});
