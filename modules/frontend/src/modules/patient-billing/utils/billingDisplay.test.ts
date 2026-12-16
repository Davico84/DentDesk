import { describe, expect, it } from "vitest";
import type { PatientAccountResponse, PaymentResponse } from "@/modules/core/services/generated/model";
import { accountMovements, balanceAfterPayment, clinicTimeLabel, describeBalance, methodDetail } from "./billingDisplay";

function payment(id: number, paidOn: string): PaymentResponse {
  return {
    id,
    amount: 50,
    method: "CASH",
    paidOn,
    registeredAt: `${paidOn}T15:00:00Z`,
    registeredByName: "Ana",
    balanceAfter: 0,
    annullable: false,
  };
}

function charge(procedureName: string, performedOn: string) {
  return { performedOn, procedureName, price: 100, dentistName: "Dra. Ríos", annulled: false };
}

describe("accountMovements", () => {
  // Scenario: Orden de los movimientos
  it("junta cargos y pagos por fecha, del más reciente al más antiguo; en el mismo día, el pago primero", () => {
    const account: PatientAccountResponse = {
      balance: 0,
      charges: [charge("Corona", "2026-12-10"), charge("Resina", "2026-12-05")],
      payments: [payment(3, "2026-12-12"), payment(2, "2026-12-10"), payment(1, "2026-12-01")],
    };
    expect(accountMovements(account).map((m) => (m.kind === "PAYMENT" ? m.payment.id : m.charge.procedureName))).toEqual([
      3, 2, "Corona", "Resina", 1,
    ]);
  });
});

describe("saldo", () => {
  it("se dice en palabras y sin signo", () => {
    expect(describeBalance(40)).toEqual({ state: "OWES", label: "Debe", amount: 40 });
    expect(describeBalance(-200)).toEqual({ state: "CREDIT", label: "A favor", amount: 200 });
    expect(describeBalance(0)).toEqual({ state: "SETTLED", label: "Al día", amount: 0 });
  });

  it("el que quedaría tras un pago es exacto en céntimos", () => {
    expect(balanceAfterPayment(0.3, 0.1)).toBe(0.2);
    expect(balanceAfterPayment(240, 300)).toBe(-60);
  });
});

describe("medio y hora", () => {
  it("el medio lleva su referencia solo si la hay", () => {
    expect(methodDetail({ method: "YAPE", reference: "8812" })).toBe("Yape · ref. 8812");
    expect(methodDetail({ method: "CASH" })).toBe("Efectivo");
  });

  it("la hora es la de la clínica, no la del navegador", () => {
    expect(clinicTimeLabel("2026-12-11T02:05:00Z")).toBe("21:05");
  });
});
