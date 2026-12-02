import { z } from "zod";
import { AMOUNT } from "@/modules/treatments/schemas/procedure";
import { LOCATION_KINDS, refineLocation } from "@/modules/treatments/schemas/treatment";

/**
 * Paridad con `TreatmentPlanItemRequest` del backend (`docs/coding-style.md` §7): procedimiento obligatorio, ubicación
 * con las mismas reglas que un tratamiento (`refineLocation`), importe opcional no negativo con dos decimales (vacío =
 * precio del tarifario). Que el procedimiento siga activo lo decide el servidor.
 */
export const planItemSchema = z
  .object({
    procedureId: z.string().min(1, "Elige un procedimiento"),
    kind: z.enum(LOCATION_KINDS),
    teeth: z.string(),
    surfaces: z.array(z.string()),
    price: z
      .string()
      .trim()
      .refine((value) => value === "" || AMOUNT.test(value), "El importe debe ser no negativo con hasta dos decimales"),
  })
  .superRefine((values, ctx) => refineLocation(values, ctx));

export type PlanItemValues = z.infer<typeof planItemSchema>;

/** Paridad con `TreatmentPlanReasonRequest`: hasta 500; abandonar exige motivo (lo exige también el servidor). */
export function planReasonSchema(required: boolean) {
  return z.object({
    reason: z
      .string()
      .trim()
      .max(500, "El motivo admite hasta 500 caracteres")
      .refine((value) => !required || value.length > 0, "El motivo es obligatorio"),
  });
}

export type PlanReasonValues = { reason: string };
