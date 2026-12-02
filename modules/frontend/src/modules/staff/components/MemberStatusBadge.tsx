import { StatusBadge } from "@/modules/core/components/StatusBadge";
import type { MemberResponseStatus } from "@/modules/core/services/generated/model";

/** Estado de un miembro (activo / inactivo), sobre la píldora genérica de `core`. */
export function MemberStatusBadge({ status }: { status?: MemberResponseStatus }) {
  const active = status === "ACTIVE";
  return <StatusBadge tone={active ? "success" : "muted"} label={active ? "Activo" : "Inactivo"} />;
}
