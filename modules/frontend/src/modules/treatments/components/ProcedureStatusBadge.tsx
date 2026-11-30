import { StatusBadge } from "@/modules/core/components/StatusBadge";

/** Estado de un procedimiento del tarifario: activo se ofrece al registrar; desactivado, no (se conserva). */
export function ProcedureStatusBadge({ active }: { active: boolean }) {
  return <StatusBadge tone={active ? "success" : "muted"} label={active ? "Activo" : "Desactivado"} />;
}
