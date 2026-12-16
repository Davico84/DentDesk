import { z } from "zod";
import { RegisterPaymentRequestMethod } from "@/modules/core/services/generated/model";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { parseCalendarDate } from "@/modules/patients/schemas/patient";
import { AMOUNT } from "@/modules/treatments/schemas/procedure";

const METHODS: readonly string[] = Object.values(RegisterPaymentRequestMethod);

/**
 * Paridad con `RegisterPaymentRequest` (`docs/coding-style.md` §7): monto obligatorio, mayor que cero y con hasta dos
 * decimales; medio de la lista; referencia opcional de hasta 60. La fecha, el autor y el saldo los fija el servidor.
 */
export const registerPaymentSchema = z.object({
  amount: z
    .string()
    .trim()
    .min(1, "El monto es obligatorio")
    .refine((value) => value === "" || AMOUNT.test(value), "Escribe el monto con punto y hasta dos decimales, como 200.50")
    .refine((value) => !AMOUNT.test(value) || Number(value) > 0, "El monto debe ser mayor que cero"),
  method: z
    .string()
    .min(1, "Elige el medio de pago")
    .refine((value) => value === "" || METHODS.includes(value), "El medio de pago no es válido"),
  reference: z.string().trim().max(60, "La referencia admite hasta 60 caracteres"),
});

export type RegisterPaymentValues = z.infer<typeof registerPaymentSchema>;

/** Paridad con `AnnulPaymentRequest`: motivo `@NotBlank @Size(max = 500)`. */
export const annulPaymentSchema = z.object({
  reason: z.string().trim().min(1, "El motivo es obligatorio").max(500, "El motivo admite hasta 500 caracteres"),
});

export type AnnulPaymentValues = z.infer<typeof annulPaymentSchema>;

/** El monto escrito, si ya es uno válido; si no, `null` (para calcular el saldo que quedaría). */
export function parseAmount(text: string): number | null {
  const value = text.trim();
  return AMOUNT.test(value) && Number(value) > 0 ? Number(value) : null;
}

/** Fecha de la caja: que exista en el calendario y no posterior a hoy en la clínica, como la exige el servidor. */
export const cashDateSchema = z
  .string()
  .refine((date) => parseCalendarDate(date) !== null, "Elige una fecha válida")
  .refine((date) => date <= clinicToday(), "La fecha no puede ser posterior a hoy");
