import type {
  PatientAccountResponse,
  PatientChargeResponse,
  PaymentResponse,
  PaymentResponseMethod,
} from "@/modules/core/services/generated/model";
import { CLINIC_TIMEZONE } from "@/modules/core/utils/clinicDate";
import { instantToClinicLocal } from "@/modules/core/utils/clinicTime";

export const METHOD_LABEL: Record<PaymentResponseMethod, string> = {
  CASH: "Efectivo",
  YAPE: "Yape",
  PLIN: "Plin",
  TRANSFER: "Transferencia",
  CARD: "Tarjeta",
};

export const methodOptions = Object.entries(METHOD_LABEL).map(([value, label]) => ({ value, label }));

/** Medio con su referencia, si la hay: "Yape · ref. 8812". */
export function methodDetail(payment: { method: PaymentResponseMethod; reference?: string }): string {
  return payment.reference ? `${METHOD_LABEL[payment.method]} · ref. ${payment.reference}` : METHOD_LABEL[payment.method];
}

/** Hora de un instante en la zona de la clínica: "21:05". */
export function clinicTimeLabel(instant: string): string {
  return instantToClinicLocal(instant, CLINIC_TIMEZONE).time;
}

export type BalanceState = "OWES" | "CREDIT" | "SETTLED";

/** El saldo como se dice en la clínica. El servidor lo manda con signo: positivo debe, negativo es a favor. */
export function describeBalance(balance: number): { state: BalanceState; label: string; amount: number } {
  if (balance > 0) return { state: "OWES", label: "Debe", amount: balance };
  if (balance < 0) return { state: "CREDIT", label: "A favor", amount: -balance };
  return { state: "SETTLED", label: "Al día", amount: 0 };
}

/** Saldo que quedaría tras un pago. En céntimos, para no arrastrar el error de los decimales binarios. */
export function balanceAfterPayment(balance: number, amount: number): number {
  return (Math.round(balance * 100) - Math.round(amount * 100)) / 100;
}

export type AccountMovement =
  | { kind: "CHARGE"; date: string; charge: PatientChargeResponse }
  | { kind: "PAYMENT"; date: string; payment: PaymentResponse };

/**
 * Cargos y pagos en una sola lista, del más reciente al más antiguo. En el mismo día van primero los pagos: un cargo no
 * tiene hora y lo habitual es cobrar después de atender. Dentro de cada grupo se respeta el orden del servidor.
 */
export function accountMovements(account: PatientAccountResponse): AccountMovement[] {
  const movements: AccountMovement[] = [
    ...account.payments.map((payment) => ({ kind: "PAYMENT" as const, date: payment.paidOn, payment })),
    ...account.charges.map((charge) => ({ kind: "CHARGE" as const, date: charge.performedOn, charge })),
  ];
  return movements.sort((a, b) => b.date.localeCompare(a.date));
}
