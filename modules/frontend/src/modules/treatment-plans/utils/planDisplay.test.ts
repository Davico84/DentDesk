import { describe, expect, it } from "vitest";
import { canPrintBudget } from "./planDisplay";

// Qué planes ofrecen imprimir su presupuesto (update-treatment-plans-printable-budget 1.1, design.md D3).
describe("canPrintBudget", () => {
  it("plan presentado o en curso: se imprime", () => {
    expect(canPrintBudget("PRESENTADO")).toBe(true);
    expect(canPrintBudget("ACEPTADO")).toBe(true);
  });

  it("plan cerrado que llegó a aceptarse: se imprime", () => {
    expect(canPrintBudget("FINALIZADO")).toBe(true);
    expect(canPrintBudget("ABANDONADO")).toBe(true);
  });

  it("borrador o anulado: no se imprime", () => {
    expect(canPrintBudget("BORRADOR")).toBe(false);
    expect(canPrintBudget("ANULADO")).toBe(false);
  });
});
