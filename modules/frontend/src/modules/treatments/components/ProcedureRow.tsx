import { Pencil, Power, PowerOff } from "lucide-react";
import { RowActionsMenu } from "@/modules/core/components/RowActionsMenu";
import type { ProcedureResponse } from "@/modules/core/services/generated/model";
import { formatPen } from "@/modules/core/utils/money";
import { ProcedureStatusBadge } from "./ProcedureStatusBadge";

/**
 * Un procedimiento del tarifario: nombre, código, estado y precio, con sus acciones (editar, desactivar o reactivar) en
 * el menú de la fila. Uno desactivado se apaga pero no se tacha: no se borró, solo deja de ofrecerse.
 */
export function ProcedureRow({
  procedure,
  onEdit,
  onToggleActive,
}: {
  procedure: ProcedureResponse;
  onEdit: () => void;
  onToggleActive: () => void;
}) {
  return (
    <li className="flex items-center gap-3 px-4 py-3">
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
          <span className={procedure.active ? "truncate font-medium" : "truncate font-medium text-muted-foreground"}>
            {procedure.name}
          </span>
          <ProcedureStatusBadge active={procedure.active} />
        </div>
        <span className="block text-xs text-muted-foreground">
          {procedure.code ? `Código ${procedure.code}` : "Sin código"}
        </span>
      </div>
      <span
        className={
          procedure.active
            ? "font-mono text-sm tabular-nums"
            : "font-mono text-sm tabular-nums text-muted-foreground"
        }
      >
        {formatPen(procedure.price)}
      </span>
      <RowActionsMenu
        label={`Acciones de ${procedure.name}`}
        actions={[
          { label: "Editar", icon: Pencil, onSelect: onEdit },
          procedure.active
            ? { label: "Desactivar", icon: PowerOff, onSelect: onToggleActive }
            : { label: "Reactivar", icon: Power, onSelect: onToggleActive },
        ]}
      />
    </li>
  );
}
