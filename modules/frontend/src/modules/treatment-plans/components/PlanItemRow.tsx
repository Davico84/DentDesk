import { Pencil, Trash2 } from "lucide-react";
import { RowActionsMenu } from "@/modules/core/components/RowActionsMenu";
import { Button } from "@/modules/core/ui/button";
import type { TreatmentPlanItemResponse } from "@/modules/core/services/generated/model";
import { formatPen } from "@/modules/core/utils/money";
import { locationLabel } from "@/modules/treatments/utils/treatmentDisplay";
import { PlanItemProgressBadge } from "./PlanItemProgressBadge";

/**
 * Un ítem del presupuesto: procedimiento, ubicación y precio. En borrador se edita o se quita desde su menú; en un plan
 * en curso muestra su avance y, si está pendiente, "Realizar".
 */
export function PlanItemRow({
  item,
  editable,
  canRealize,
  onEdit,
  onRemove,
  onRealize,
}: {
  item: TreatmentPlanItemResponse;
  editable: boolean;
  canRealize: boolean;
  onEdit: () => void;
  onRemove: () => void;
  onRealize: () => void;
}) {
  return (
    <li className="flex items-center gap-3 px-4 py-3">
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
          <span className="truncate font-medium">{item.procedureName}</span>
          {item.progress ? <PlanItemProgressBadge progress={item.progress} /> : null}
        </div>
        <span className="block text-xs text-muted-foreground">
          {locationLabel(item)}
          {item.procedureCode ? ` · ${item.procedureCode}` : ""}
        </span>
      </div>
      <span className="font-mono text-sm tabular-nums">{formatPen(item.price)}</span>
      {canRealize && item.progress === "PENDIENTE" ? (
        <Button size="sm" variant="outline" onClick={onRealize}>
          Realizar
        </Button>
      ) : null}
      {editable ? (
        <RowActionsMenu
          label={`Acciones de ${item.procedureName}`}
          actions={[
            { label: "Editar", icon: Pencil, onSelect: onEdit },
            { label: "Quitar", icon: Trash2, onSelect: onRemove },
          ]}
        />
      ) : null}
    </li>
  );
}
