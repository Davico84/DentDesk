import type { PaymentResponse } from "@/modules/core/services/generated/model";
import { longCalendarDateLabel } from "@/modules/core/utils/dateLabel";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { amountInWords } from "./amountInWords";
import { describeBalance, methodDetail } from "./billingDisplay";

export const RECEIPT_DISCLAIMER = "Constancia interna. No reemplaza la boleta, factura o recibo por honorarios electrónico.";

const BALANCE_LABEL = { OWES: "Saldo pendiente", CREDIT: "Saldo a favor", SETTLED: "Saldo pendiente" } as const;

export interface ReceiptContent {
  clinicName: string;
  number: string;
  annulled: boolean;
  patientName: string;
  amount: string;
  amountInWords: string;
  details: { label: string; value: string }[];
  balance: { label: string; value: string };
  disclaimer: string;
  fileName: string;
}

/**
 * Lo que dice la constancia de un pago (add-patient-billing D6). Nunca nombra tratamientos: viaja por WhatsApp a un
 * teléfono quizá compartido. El saldo es el que quedó al registrar el pago (`balanceAfter`), no el de hoy: volver a
 * emitirlo da el mismo papel. El archivo tampoco lleva el nombre del paciente.
 */
export function receiptContent({
  clinicName,
  patientName,
  payment,
}: {
  clinicName: string;
  patientName: string;
  payment: PaymentResponse;
}): ReceiptContent {
  const balance = describeBalance(payment.balanceAfter);
  return {
    clinicName,
    number: `N° ${String(payment.id).padStart(6, "0")}`,
    annulled: Boolean(payment.annulment),
    patientName,
    amount: formatPen(payment.amount),
    amountInWords: amountInWords(payment.amount),
    details: [
      { label: "Concepto", value: "Pago a cuenta" },
      { label: "Fecha", value: longCalendarDateLabel(payment.paidOn) },
      { label: "Medio de pago", value: methodDetail(payment) },
      { label: "Recibido por", value: payment.registeredByName },
    ],
    balance: { label: `${BALANCE_LABEL[balance.state]} después de este pago`, value: formatPen(balance.amount) },
    disclaimer: RECEIPT_DISCLAIMER,
    fileName: `constancia-${payment.id}.pdf`,
  };
}
