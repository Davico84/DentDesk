import { z } from "zod";
import { clinicToday } from "@/modules/core/utils/clinicDate";

/** Monto en soles: hasta 8 enteros y 2 decimales, como `@Digits(integer = 8, fraction = 2)` del servidor. */
const AMOUNT = /^\d{1,8}(\.\d{1,2})?$/;

const amountField = (required: string) =>
  z
    .string()
    .trim()
    .min(1, required)
    .refine((value) => AMOUNT.test(value), "Usa hasta 8 enteros y 2 decimales, sin signo")
    .refine((value) => !AMOUNT.test(value) || Number(value) > 0, "Debe ser mayor que cero");

const reasonField = z
  .string()
  .trim()
  .min(1, "El motivo es obligatorio")
  .max(500, "El motivo admite hasta 500 caracteres");

/**
 * Paridad con `RegisterSubscriptionPaymentRequest` (add-platform-console design.md D6): plan obligatorio ≤ 30, monto > 0
 * con hasta 8 enteros y 2 decimales, meses 1–24, transferencia obligatoria y no posterior a hoy en Perú
 * (`clinicToday`, America/Lima; el servidor decide en última instancia), número de operación obligatorio ≤ 60. El
 * `requestId` lo pone el formulario, no la persona.
 */
export const paymentSchema = z.object({
  planCode: z.string().min(1, "Elige el plan").max(30),
  amount: amountField("El monto es obligatorio"),
  months: z
    .number({ error: "Indica los meses" })
    .int("Los meses son un número entero")
    .min(1, "Entre 1 y 24 meses")
    .max(24, "Entre 1 y 24 meses"),
  transferredOn: z
    .string()
    .min(1, "La fecha de la transferencia es obligatoria")
    .refine((date) => date <= clinicToday(), "La transferencia no puede ser posterior a hoy"),
  operationNumber: z
    .string()
    .trim()
    .min(1, "El número de operación es obligatorio")
    .max(60, "El número de operación admite hasta 60 caracteres"),
});
export type PaymentValues = z.infer<typeof paymentSchema>;

/** Paridad con `GrantSubscriptionCourtesyRequest`: días 1–365 y motivo obligatorio ≤ 500. */
export const courtesySchema = z.object({
  days: z
    .number({ error: "Indica los días" })
    .int("Los días son un número entero")
    .min(1, "Entre 1 y 365 días")
    .max(365, "Entre 1 y 365 días"),
  reason: reasonField,
});
export type CourtesyValues = z.infer<typeof courtesySchema>;

/** Paridad con `AnnulSubscriptionPeriodRequest`: motivo obligatorio ≤ 500. */
export const annulSchema = z.object({ reason: reasonField });
export type AnnulValues = z.infer<typeof annulSchema>;

/** Paridad con `PlanListPriceRequest`: precio > 0 con hasta 8 enteros y 2 decimales. */
export const listPriceSchema = z.object({ listPrice: amountField("El precio es obligatorio") });
export type ListPriceValues = z.infer<typeof listPriceSchema>;

/** Paridad con `PlatformOrganizationRequest`: nombre 2–120 y correo válido ≤ 254. */
export const createClinicSchema = z.object({
  organizationName: z
    .string()
    .trim()
    .min(2, "El nombre debe tener al menos 2 caracteres")
    .max(120, "El nombre admite hasta 120 caracteres"),
  adminEmail: z
    .string()
    .trim()
    .min(1, "El correo es obligatorio")
    .max(254, "El correo admite hasta 254 caracteres")
    .check(z.email("Correo electrónico no válido")),
});
export type CreateClinicValues = z.infer<typeof createClinicSchema>;
