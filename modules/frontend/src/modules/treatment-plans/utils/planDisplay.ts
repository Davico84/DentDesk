import type { StatusTone } from "@/modules/core/components/StatusBadge";
import type { TreatmentPlanResponseStatus } from "@/modules/core/services/generated/model";

export const PLAN_STATUS: Record<TreatmentPlanResponseStatus, { label: string; tone: StatusTone }> = {
  BORRADOR: { label: "Borrador", tone: "muted" },
  PRESENTADO: { label: "Presentado", tone: "warning" },
  ACEPTADO: { label: "En curso", tone: "success" },
  FINALIZADO: { label: "Finalizado", tone: "success" },
  ABANDONADO: { label: "Abandonado", tone: "muted" },
  ANULADO: { label: "Anulado", tone: "muted" },
};

/** Qué puede hacer el profesional en cada estado (la matriz completa la hace cumplir el servidor). */
export function planActions(status: TreatmentPlanResponseStatus) {
  return {
    editItems: status === "BORRADOR",
    present: status === "BORRADOR",
    accept: status === "PRESENTADO",
    annul: status === "BORRADOR" || status === "PRESENTADO",
    realize: status === "ACEPTADO",
    finalize: status === "ACEPTADO",
    abandon: status === "ACEPTADO",
    copy: status === "ANULADO" || status === "ABANDONADO",
  };
}

/**
 * Si el presupuesto del plan se puede imprimir (update-treatment-plans-printable-budget D3): el que fue presentado,
 * vigente o cerrado tras aceptarse. Ni el borrador (los precios aún cambian) ni el anulado (nunca rigió). La usan el
 * botón y la ruta del documento, para que no diverjan.
 */
export function canPrintBudget(status: TreatmentPlanResponseStatus): boolean {
  return status === "PRESENTADO" || status === "ACEPTADO" || status === "FINALIZADO" || status === "ABANDONADO";
}
