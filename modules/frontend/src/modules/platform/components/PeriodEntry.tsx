import type { PlatformSubscriptionPeriodResponse } from "@/modules/core/services/generated/model";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import { Button } from "@/modules/core/ui/button";
import { calendarDateLabel, dateLabel } from "@/modules/core/utils/dateLabel";
import { formatPen } from "@/modules/core/utils/money";
import { cn } from "@/modules/core/utils/cn";
import { periodKindLabel } from "../utils/platformDisplay";

/**
 * Un periodo del historial: tipo, fechas, plan, monto, meses, número de operación, motivo y quién lo registró. Un
 * anulado sigue a la vista, tachado, con su motivo. Solo el último vigente ofrece Anular (lo decide el padre).
 */
export function PeriodEntry({
  period,
  onAnnul,
}: {
  period: PlatformSubscriptionPeriodResponse;
  onAnnul?: (period: PlatformSubscriptionPeriodResponse) => void;
}) {
  const annulled = !!period.annulment;
  const details = [
    period.planName ? `Plan ${period.planName}` : null,
    period.months ? (period.months === 1 ? "1 mes" : `${period.months} meses`) : null,
    period.operationNumber ? `op. ${period.operationNumber}` : null,
    period.transferredOn ? `transferido el ${calendarDateLabel(period.transferredOn)}` : null,
  ].filter(Boolean);

  return (
    <li className="grid grid-cols-[minmax(0,1fr)_auto] items-start gap-x-4 gap-y-1 px-4 py-3.5 sm:grid-cols-[7rem_minmax(0,1fr)_auto]">
      <span className="flex items-center gap-2 text-sm font-semibold text-muted-foreground">
        {periodKindLabel(period)}
        {annulled ? <StatusBadge tone="muted" label="Anulado" /> : null}
      </span>
      <div className={cn("col-span-2 row-start-2 min-w-0 sm:col-span-1 sm:row-start-auto", annulled && "opacity-60")}>
        <p className={cn("font-medium tabular-nums", annulled && "line-through")}>
          {calendarDateLabel(period.coversFrom)} – {calendarDateLabel(period.coversUntil)}
          {period.amount != null ? <span className="font-normal"> · {formatPen(period.amount)}</span> : null}
        </p>
        {details.length > 0 ? <p className="text-sm text-muted-foreground wrap-anywhere">{details.join(" · ")}</p> : null}
        {period.reason ? <p className="text-sm text-muted-foreground">“{period.reason}”</p> : null}
        {period.annulment ? (
          <p className="text-sm text-muted-foreground">
            Anulado el {dateLabel(period.annulment.annulledAt)}: “{period.annulment.reason}”
          </p>
        ) : null}
        <p className="text-xs text-muted-foreground">
          Registró {period.registeredByName} el {dateLabel(period.registeredAt)}
        </p>
      </div>
      {onAnnul ? (
        <Button variant="outline" size="sm" className="justify-self-end" onClick={() => onAnnul(period)}>
          Anular
        </Button>
      ) : null}
    </li>
  );
}
