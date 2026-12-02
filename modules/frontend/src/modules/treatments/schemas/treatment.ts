import { z } from "zod";
import { applicableSurfaces, isFdiValid, type ToothSurfaceCode } from "@/modules/core/utils/fdiTeeth";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { AMOUNT } from "./procedure";

export const LOCATION_KINDS = ["GENERAL", "TOOTH", "TOOTH_RANGE"] as const;
export type LocationKind = (typeof LOCATION_KINDS)[number];

/** Piezas escritas como "14, 15, 16": números separados por coma o espacio. */
export function parseTeeth(text: string): number[] {
  return text
    .split(/[\s,]+/)
    .filter(Boolean)
    .map(Number);
}

/**
 * Paridad con `RegisterTreatmentRequest` y con las reglas de ubicación del servidor (`docs/coding-style.md` §7):
 * procedimiento y fecha obligatorios, fecha no posterior a hoy en la clínica (`clinicToday`, America/Lima, como el
 * servidor), importe opcional no negativo con dos decimales, observación hasta 1000. Ubicación: `GENERAL` sin piezas
 * ni superficies; `TOOTH` con una pieza FDI válida y superficies que le apliquen; `TOOTH_RANGE` con dos o más piezas
 * válidas y distintas, sin superficies. Que el procedimiento siga activo, la Historia sellada y la nota sea del
 * paciente lo decide el servidor.
 */
export const registerTreatmentSchema = z
  .object({
    procedureId: z.string().min(1, "Elige un procedimiento"),
    performedOn: z
      .string()
      .min(1, "La fecha de realización es obligatoria")
      .refine((date) => date <= clinicToday(), "La fecha no puede ser posterior a hoy"),
    kind: z.enum(LOCATION_KINDS),
    teeth: z.string(),
    surfaces: z.array(z.string()),
    price: z
      .string()
      .trim()
      .refine((value) => value === "" || AMOUNT.test(value), "El importe debe ser no negativo con hasta dos decimales"),
    observation: z.string().max(1000, "La observación admite hasta 1000 caracteres"),
  })
  .superRefine((values, ctx) => refineLocation(values, ctx));

/** Campos de ubicación de un formulario (registro de tratamiento o ítem de un plan). */
export interface LocationFormValues {
  kind: LocationKind;
  teeth: string;
  surfaces: string[];
}

/**
 * Reglas de ubicación, en paridad con `TreatmentLocation` del servidor: `GENERAL` sin piezas; `TOOTH` con una pieza FDI
 * válida y superficies que le apliquen; `TOOTH_RANGE` con dos o más piezas válidas y distintas. La usan el registro de
 * tratamientos y los ítems del plan (add-treatment-plans).
 */
export function refineLocation(values: LocationFormValues, ctx: z.RefinementCtx) {
    const teeth = parseTeeth(values.teeth);
    if (values.kind === "GENERAL") return;
    const invalid = teeth.find((tooth) => !Number.isInteger(tooth) || !isFdiValid(tooth));
    if (invalid !== undefined) {
      ctx.addIssue({ code: "custom", path: ["teeth"], message: `La pieza ${invalid} no es un número FDI válido` });
      return;
    }
    if (values.kind === "TOOTH") {
      if (teeth.length !== 1) {
        ctx.addIssue({ code: "custom", path: ["teeth"], message: "Indica una sola pieza" });
        return;
      }
      const applicable = applicableSurfaces(teeth[0]);
      const wrong = values.surfaces.find((surface) => !applicable.includes(surface as ToothSurfaceCode));
      if (wrong) {
        ctx.addIssue({ code: "custom", path: ["surfaces"], message: "Esa superficie no aplica a la pieza" });
      }
      return;
    }
    if (teeth.length < 2) {
      ctx.addIssue({ code: "custom", path: ["teeth"], message: "Un rango lleva al menos dos piezas" });
    } else if (new Set(teeth).size !== teeth.length) {
      ctx.addIssue({ code: "custom", path: ["teeth"], message: "Hay una pieza repetida en el rango" });
    }
}

export type RegisterTreatmentValues = z.infer<typeof registerTreatmentSchema>;

/** Paridad con `AnnulTreatmentRequest`: motivo `@NotBlank @Size(max = 500)`. */
export const annulTreatmentSchema = z.object({
  reason: z.string().trim().min(1, "El motivo es obligatorio").max(500, "El motivo admite hasta 500 caracteres"),
});

export type AnnulTreatmentValues = z.infer<typeof annulTreatmentSchema>;
