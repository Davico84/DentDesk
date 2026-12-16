import type { PatientChargeResponse } from "@/modules/core/services/generated/model";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import { cn } from "@/modules/core/utils/cn";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";

/** Cargo de la cuenta: un tratamiento realizado, solo con sus datos administrativos (ADR-0023). */
export function ChargeRow({ charge }: { charge: PatientChargeResponse }) {
  return (
    <li className="flex flex-wrap items-center gap-x-3 gap-y-0.5 px-4 py-3">
      <p className="min-w-0 flex-1 text-xs font-medium text-muted-foreground">Cargo</p>
      {charge.annulled ? <StatusBadge tone="muted" label="Anulado" /> : null}
      <span className={cn("min-w-[13ch] text-right font-mono text-sm tabular-nums", charge.annulled && "text-muted-foreground line-through")}>
        {formatPen(charge.price)}
      </span>
      <div className="w-full">
        <p className={cn("wrap-anywhere font-medium", charge.annulled && "text-muted-foreground line-through")}>
          {charge.procedureName}
          {charge.procedureCode ? (
            <span className="ml-2 text-xs font-normal text-muted-foreground">{charge.procedureCode}</span>
          ) : null}
        </p>
        <p className="text-xs text-muted-foreground">
          {calendarDateLabel(charge.performedOn)} · {charge.dentistName}
        </p>
      </div>
    </li>
  );
}
