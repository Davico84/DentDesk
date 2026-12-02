import { StatusBadge } from "@/modules/core/components/StatusBadge";

/** Avance de un ítem de un plan aceptado: realizado (hay un tratamiento sin anular) o pendiente. */
export function PlanItemProgressBadge({ progress }: { progress: string }) {
  return progress === "REALIZADO" ? (
    <StatusBadge tone="success" label="Realizado" />
  ) : (
    <StatusBadge tone="warning" label="Pendiente" />
  );
}
