import { Pencil } from "lucide-react";
import { Button } from "@/modules/core/ui/button";
import type { ProcedureResponse } from "@/modules/core/services/generated/model";
import { formatPen } from "../utils/treatmentDisplay";

/** Un procedimiento del tarifario: nombre, código, precio y sus acciones (editar, desactivar o reactivar). */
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
    <li className="flex flex-wrap items-center gap-3 px-4 py-3">
      <div className="min-w-0 flex-1">
        <p className={procedure.active ? "font-medium" : "font-medium text-muted-foreground line-through"}>
          {procedure.name}
        </p>
        <p className="text-xs text-muted-foreground">
          {procedure.code ? `Código ${procedure.code}` : "Sin código"}
          {procedure.active ? "" : " · Desactivado"}
        </p>
      </div>
      <span className="font-mono text-sm tabular-nums">{formatPen(procedure.price)}</span>
      <div className="flex gap-1">
        <Button variant="ghost" size="sm" onClick={onEdit} aria-label={`Editar ${procedure.name}`}>
          <Pencil className="size-4" aria-hidden="true" />
        </Button>
        <Button variant="outline" size="sm" onClick={onToggleActive}>
          {procedure.active ? "Desactivar" : "Reactivar"}
        </Button>
      </div>
    </li>
  );
}
