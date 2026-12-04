import type { TreatmentPlanResponse } from "@/modules/core/services/generated/model";

/**
 * Nota fija al pie del presupuesto impreso (update-treatment-plans-printable-budget): sin plazo de vigencia, para no
 * comprometer a la clínica con uno que no eligió; calza con las adendas, que serán presupuestos nuevos.
 */
export const BUDGET_FOOTNOTE =
  "Los precios pueden variar si durante el tratamiento aparecen hallazgos no previstos; cualquier cambio se presenta " +
  "como un nuevo presupuesto.";

/** Número del papel: el plan y el bloque ("N° 42-1"), sin inventar una numeración nueva (design.md D6). */
export function budgetNumber(plan: Pick<TreatmentPlanResponse, "id">, blockNumber: number): string {
  return `N° ${plan.id}-${blockNumber}`;
}

const LONG_DATE = new Intl.DateTimeFormat("es-PE", { day: "numeric", month: "long", year: "numeric" });

/**
 * Fecha de un instante en la hora local del navegador (la de la clínica): "4 de diciembre de 2026". No recorta el ISO
 * en UTC, que en Lima corre al día siguiente lo que pasó después de las 19:00, y en un papel firmado la fecha importa.
 */
export function instantDateLabel(instant: string | null | undefined): string {
  if (!instant) return "";
  const date = new Date(instant);
  return Number.isNaN(date.getTime()) ? "" : LONG_DATE.format(date);
}
