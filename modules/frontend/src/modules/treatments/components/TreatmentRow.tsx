import type { TreatmentResponse } from "@/modules/core/services/generated/model";
import { Button } from "@/modules/core/ui/button";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { formatPen } from "@/modules/core/utils/money";
import { locationLabel } from "../utils/treatmentDisplay";

/**
 * Un tratamiento realizado: procedimiento, ubicación, fecha, precio y firmante. Anulado: tachado, con su motivo, y
 * sigue visible (libro de actas). "Anular" solo aparece para quien lo registró.
 */
export function TreatmentRow({
  treatment,
  canAnnul,
  onAnnul,
}: {
  treatment: TreatmentResponse;
  canAnnul: boolean;
  onAnnul: () => void;
}) {
  const annulled = treatment.status === "ANULADO";
  return (
    <li className="flex flex-wrap items-start gap-3 px-4 py-3">
      <div className="min-w-0 flex-1">
        <p className={annulled ? "font-medium text-muted-foreground line-through" : "font-medium"}>
          {treatment.procedureName}
          {treatment.procedureCode ? (
            <span className="ml-2 text-xs font-normal text-muted-foreground">{treatment.procedureCode}</span>
          ) : null}
        </p>
        <p className="text-xs text-muted-foreground">
          {locationLabel(treatment)} · {calendarDateLabel(treatment.performedOn)} · {treatment.signer.fullName}
          {treatment.signer.copNumber ? ` (COP ${treatment.signer.copNumber})` : ""}
        </p>
        {treatment.observation ? <p className="mt-1 text-sm">{treatment.observation}</p> : null}
        {annulled && treatment.annulment ? (
          <p className="mt-1 text-sm text-destructive">
            Anulado: {treatment.annulment.reason}
          </p>
        ) : null}
      </div>
      <span className={annulled ? "font-mono text-sm tabular-nums text-muted-foreground line-through" : "font-mono text-sm tabular-nums"}>
        {formatPen(treatment.price)}
      </span>
      {canAnnul && !annulled ? (
        <Button variant="ghost" size="sm" onClick={onAnnul}>
          Anular
        </Button>
      ) : null}
    </li>
  );
}
