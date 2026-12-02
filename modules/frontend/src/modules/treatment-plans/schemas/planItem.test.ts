import { describe, expect, it } from "vitest";
import type { LocationKind } from "@/modules/treatments/schemas/treatment";
import { planItemSchema, planReasonSchema } from "./planItem";

// Paridad con TreatmentPlanItemRequest y TreatmentPlanReasonRequest (add-treatment-plans 4.2).
const VALID = { procedureId: "1", kind: "GENERAL" as LocationKind, teeth: "", surfaces: [] as string[], price: "" };

function errorsOf(values: Partial<typeof VALID>) {
  const result = planItemSchema.safeParse({ ...VALID, ...values });
  return result.success ? [] : result.error.issues.map((i) => i.path.join("."));
}

describe("planItemSchema", () => {
  it("acepta un ítem general con el precio del tarifario", () => {
    expect(errorsOf({})).toEqual([]);
  });

  it("exige el procedimiento", () => {
    expect(errorsOf({ procedureId: "" })).toEqual(["procedureId"]);
  });

  it("aplica las reglas de ubicación de un tratamiento", () => {
    expect(errorsOf({ kind: "TOOTH", teeth: "16", surfaces: ["MESIAL"] })).toEqual([]);
    expect(errorsOf({ kind: "TOOTH", teeth: "11", surfaces: ["OCLUSAL"] })).toEqual(["surfaces"]);
    expect(errorsOf({ kind: "TOOTH_RANGE", teeth: "14" })).toEqual(["teeth"]);
  });

  it("acepta un importe cero o con dos decimales y rechaza negativos o tres decimales", () => {
    expect(errorsOf({ price: "0" })).toEqual([]);
    expect(errorsOf({ price: "70.50" })).toEqual([]);
    expect(errorsOf({ price: "-1" })).toEqual(["price"]);
    expect(errorsOf({ price: "1.234" })).toEqual(["price"]);
  });
});

describe("planReasonSchema", () => {
  it("abandonar exige motivo; anular no", () => {
    expect(planReasonSchema(true).safeParse({ reason: "  " }).success).toBe(false);
    expect(planReasonSchema(true).safeParse({ reason: "no volvió" }).success).toBe(true);
    expect(planReasonSchema(false).safeParse({ reason: "" }).success).toBe(true);
    expect(planReasonSchema(false).safeParse({ reason: "x".repeat(501) }).success).toBe(false);
  });
});
