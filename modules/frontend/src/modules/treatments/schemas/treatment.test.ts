import { describe, expect, it } from "vitest";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { annulTreatmentSchema, registerTreatmentSchema, type LocationKind } from "./treatment";
import { procedureSchema } from "./procedure";

// Paridad con RegisterTreatmentRequest, AnnulTreatmentRequest, ProcedureRequest y las reglas de ubicación del servidor
// (add-treatments 5.1).
const VALID = {
  procedureId: "1",
  performedOn: clinicToday(),
  kind: "GENERAL" as LocationKind,
  teeth: "",
  surfaces: [] as string[],
  price: "",
  observation: "",
};

function errorsOf(values: Partial<typeof VALID>) {
  const result = registerTreatmentSchema.safeParse({ ...VALID, ...values });
  return result.success ? [] : result.error.issues.map((i) => i.path.join("."));
}

describe("registerTreatmentSchema", () => {
  it("acepta un tratamiento general con el precio del tarifario", () => {
    expect(errorsOf({})).toEqual([]);
  });

  it("exige procedimiento y fecha", () => {
    expect(errorsOf({ procedureId: "", performedOn: "" })).toEqual(["procedureId", "performedOn"]);
  });

  it("rechaza una fecha futura en la clínica", () => {
    expect(errorsOf({ performedOn: "2999-01-01" })).toEqual(["performedOn"]);
  });

  it("acepta un importe cero o con dos decimales y rechaza negativos o tres decimales", () => {
    expect(errorsOf({ price: "0" })).toEqual([]);
    expect(errorsOf({ price: "60.50" })).toEqual([]);
    expect(errorsOf({ price: "-1" })).toEqual(["price"]);
    expect(errorsOf({ price: "10.555" })).toEqual(["price"]);
  });

  it("una pieza con superficies que le aplican", () => {
    expect(errorsOf({ kind: "TOOTH", teeth: "16", surfaces: ["MESIAL", "OCLUSAL"] })).toEqual([]);
    expect(errorsOf({ kind: "TOOTH", teeth: "11", surfaces: ["OCLUSAL"] })).toEqual(["surfaces"]);
  });

  it("una pieza exige un solo número FDI válido", () => {
    expect(errorsOf({ kind: "TOOTH", teeth: "" })).toEqual(["teeth"]);
    expect(errorsOf({ kind: "TOOTH", teeth: "16, 17" })).toEqual(["teeth"]);
    expect(errorsOf({ kind: "TOOTH", teeth: "19" })).toEqual(["teeth"]);
    expect(errorsOf({ kind: "TOOTH", teeth: "85" })).toEqual([]);
  });

  it("un rango exige dos o más piezas válidas y distintas", () => {
    expect(errorsOf({ kind: "TOOTH_RANGE", teeth: "14, 15, 16" })).toEqual([]);
    expect(errorsOf({ kind: "TOOTH_RANGE", teeth: "14" })).toEqual(["teeth"]);
    expect(errorsOf({ kind: "TOOTH_RANGE", teeth: "14, 15, 14" })).toEqual(["teeth"]);
    expect(errorsOf({ kind: "TOOTH_RANGE", teeth: "14, 49" })).toEqual(["teeth"]);
  });

  it("limita la observación a 1000 caracteres", () => {
    expect(errorsOf({ observation: "x".repeat(1001) })).toEqual(["observation"]);
  });
});

describe("annulTreatmentSchema", () => {
  it("exige un motivo no vacío de hasta 500 caracteres", () => {
    expect(annulTreatmentSchema.safeParse({ reason: "pieza equivocada" }).success).toBe(true);
    expect(annulTreatmentSchema.safeParse({ reason: "   " }).success).toBe(false);
    expect(annulTreatmentSchema.safeParse({ reason: "x".repeat(501) }).success).toBe(false);
  });
});

describe("procedureSchema", () => {
  it("exige nombre y precio no negativo con hasta dos decimales; el código es opcional", () => {
    expect(procedureSchema.safeParse({ name: "Profilaxis", code: "", price: "50" }).success).toBe(true);
    expect(procedureSchema.safeParse({ name: "  ", code: "", price: "50" }).success).toBe(false);
    expect(procedureSchema.safeParse({ name: "Profilaxis", code: "", price: "" }).success).toBe(false);
    expect(procedureSchema.safeParse({ name: "Profilaxis", code: "", price: "-1" }).success).toBe(false);
    expect(procedureSchema.safeParse({ name: "Profilaxis", code: "x".repeat(31), price: "1" }).success).toBe(false);
  });
});
