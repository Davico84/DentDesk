import { describe, expect, it } from "vitest";
import type { PaymentResponse } from "@/modules/core/services/generated/model";
import { receiptContent } from "./receiptContent";

// Scenarios de "Constancia del pago en PDF" sobre su contenido (add-patient-billing D6).
const PAYMENT: PaymentResponse = {
  id: 42,
  amount: 200,
  method: "YAPE",
  reference: "8812",
  paidOn: "2026-12-11",
  registeredAt: "2026-12-11T15:00:00Z",
  registeredByName: "Ana Recepción",
  balanceAfter: 40,
  annullable: true,
};

function rowsOf(overrides: Partial<PaymentResponse> = {}) {
  const content = receiptContent({
    clinicName: "Clínica Peñaflor",
    patientName: "Íñigo Muñoz",
    payment: { ...PAYMENT, ...overrides },
  });
  // `Intl` separa el símbolo con un espacio duro: aquí da igual.
  const plain = (text: string) => text.replace(/\s/g, " ");
  return {
    content,
    amount: plain(content.amount),
    details: content.details.map(({ label, value }) => [label, plain(value)]),
    balance: [content.balance.label, plain(content.balance.value)],
  };
}

describe("receiptContent", () => {
  // Scenario: Constancia de un pago
  it("lleva clínica, paciente, número, fecha, monto en cifras y letras, medio, referencia, quién lo recibió, saldo y la aclaración", () => {
    const { content, amount, details, balance } = rowsOf();
    expect(content).toMatchObject({
      clinicName: "Clínica Peñaflor",
      patientName: "Íñigo Muñoz",
      number: "N° 000042",
      amountInWords: "doscientos con 00/100 soles",
      annulled: false,
      disclaimer: "Constancia interna. No reemplaza la boleta, factura o recibo por honorarios electrónico.",
    });
    expect(amount).toBe("S/ 200.00");
    expect(details).toEqual([
      ["Concepto", "Pago a cuenta"],
      ["Fecha", "11 de diciembre de 2026"],
      ["Medio de pago", "Yape · ref. 8812"],
      ["Recibido por", "Ana Recepción"],
    ]);
    expect(balance).toEqual(["Saldo pendiente después de este pago", "S/ 40.00"]);
  });

  it("sin referencia no la menciona", () => {
    expect(rowsOf({ reference: undefined }).details).toContainEqual(["Medio de pago", "Yape"]);
  });

  it("dice si el saldo quedó a favor o en cero", () => {
    expect(rowsOf({ balanceAfter: -60 }).balance).toEqual(["Saldo a favor después de este pago", "S/ 60.00"]);
    expect(rowsOf({ balanceAfter: 0 }).balance).toEqual(["Saldo pendiente después de este pago", "S/ 0.00"]);
  });

  // Scenario: Pago anulado
  it("un pago anulado sale marcado, sin el motivo", () => {
    const annulment = { reason: "monto equivocado", annulledByName: "Ana", annulledAt: "2026-12-11T16:00:00Z" };
    const { content } = rowsOf({ annulment });
    expect(content.annulled).toBe(true);
    expect(JSON.stringify(content)).not.toContain("monto equivocado");
  });

  it("el nombre del archivo no identifica al paciente", () => {
    expect(rowsOf().content.fileName).toBe("constancia-42.pdf");
  });
});
