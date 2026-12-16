import { describe, expect, it } from "vitest";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { addDays } from "@/modules/core/utils/clinicTime";
import { annulPaymentSchema, cashDateSchema, parseAmount, registerPaymentSchema } from "./payment";

const VALID = { amount: "200", method: "YAPE", reference: "8812" };

function firstError(values: Partial<typeof VALID>) {
  const result = registerPaymentSchema.safeParse({ ...VALID, ...values });
  return result.success ? null : [result.error.issues[0].path[0], result.error.issues[0].message];
}

// Scenarios "Monto inválido", "Medio inválido" y "Referencia en blanco" en la interfaz (paridad con el DTO).
describe("registerPaymentSchema", () => {
  it.each(["200", "0.01", "99999999.99"])("acepta el monto %s", (amount) => {
    expect(firstError({ amount })).toBeNull();
  });

  it.each([
    ["", "El monto es obligatorio"],
    ["0", "El monto debe ser mayor que cero"],
    ["0.00", "El monto debe ser mayor que cero"],
    ["-5", "Escribe el monto con punto y hasta dos decimales, como 200.50"],
    ["10.555", "Escribe el monto con punto y hasta dos decimales, como 200.50"],
    ["10,5", "Escribe el monto con punto y hasta dos decimales, como 200.50"],
    ["100000000", "Escribe el monto con punto y hasta dos decimales, como 200.50"],
  ])("rechaza el monto '%s'", (amount, message) => {
    expect(firstError({ amount })).toEqual(["amount", message]);
  });

  it("exige un medio de la lista", () => {
    expect(firstError({ method: "" })).toEqual(["method", "Elige el medio de pago"]);
    expect(firstError({ method: "BITCOIN" })).toEqual(["method", "El medio de pago no es válido"]);
  });

  it("la referencia es opcional, se recorta y admite hasta 60", () => {
    expect(registerPaymentSchema.parse({ ...VALID, reference: "   " }).reference).toBe("");
    expect(firstError({ reference: "x".repeat(60) })).toBeNull();
    expect(firstError({ reference: "x".repeat(61) })?.[0]).toBe("reference");
  });
});

describe("annulPaymentSchema", () => {
  it("exige un motivo de hasta 500 caracteres", () => {
    expect(annulPaymentSchema.safeParse({ reason: "   " }).success).toBe(false);
    expect(annulPaymentSchema.safeParse({ reason: "x".repeat(501) }).success).toBe(false);
    expect(annulPaymentSchema.safeParse({ reason: "monto equivocado" }).success).toBe(true);
  });
});

describe("cashDateSchema", () => {
  it("acepta hasta hoy y rechaza la futura, la incompleta y la que no existe en el calendario", () => {
    expect(cashDateSchema.safeParse(clinicToday()).success).toBe(true);
    for (const date of [addDays(clinicToday(), 1), "", "2026-02", "2026-02-31"]) {
      expect(cashDateSchema.safeParse(date).success).toBe(false);
    }
  });
});

describe("parseAmount", () => {
  it("solo devuelve montos que el formulario aceptaría", () => {
    expect(parseAmount(" 40.5 ")).toBe(40.5);
    expect(parseAmount("0")).toBeNull();
    expect(parseAmount("abc")).toBeNull();
  });
});
