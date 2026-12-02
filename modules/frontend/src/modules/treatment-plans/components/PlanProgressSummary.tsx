import type { TreatmentPlanResponse } from "@/modules/core/services/generated/model";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";

/** Avance de un plan aceptado: aprobado, realizado y pendiente, con una barra de lo realizado. */
export function PlanProgressSummary({ plan }: { plan: TreatmentPlanResponse }) {
  const approved = plan.approvedAmount ?? 0;
  const realized = plan.realizedAmount ?? 0;
  const percent = approved > 0 ? Math.round((realized / approved) * 100) : 0;
  return (
    <div className="flex flex-col gap-2">
      <dl className="grid grid-cols-3 gap-3 text-sm">
        <div>
          <dt className="text-muted-foreground">Aprobado</dt>
          <dd className="font-mono font-semibold tabular-nums">{formatPen(approved)}</dd>
        </div>
        <div>
          <dt className="text-muted-foreground">Realizado</dt>
          <dd className="font-mono font-semibold tabular-nums">{formatPen(realized)}</dd>
        </div>
        <div>
          <dt className="text-muted-foreground">Pendiente</dt>
          <dd className="font-mono font-semibold tabular-nums">{formatPen(plan.pendingAmount ?? 0)}</dd>
        </div>
      </dl>
      <div
        className="h-2 overflow-hidden rounded-full bg-muted"
        role="progressbar"
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={percent}
        aria-label="Avance del plan"
      >
        <div className="h-full rounded-full bg-success transition-[width] duration-300" style={{ width: `${percent}%` }} />
      </div>
    </div>
  );
}
