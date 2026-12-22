import type { SubscriptionPeriodResponse } from "@/modules/core/services/generated/model";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import { cn } from "@/modules/core/utils/cn";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { formatPen } from "@/modules/core/utils/money";

/** Un periodo pagado o de cortesía. Un anulado sigue a la vista, tachado y marcado con texto. */
export function SubscriptionPeriodRow({ period }: { period: SubscriptionPeriodResponse }) {
  const struck = period.annulled && "text-muted-foreground line-through";
  const title = period.kind === "PAYMENT" ? "Pago" : "Cortesía";
  return (
    <li className="flex flex-wrap items-center gap-x-3 gap-y-0.5 px-4 py-3">
      <p className={cn("min-w-0 flex-1 font-medium", struck)}>
        {title}
        {period.planName ? ` · Plan ${period.planName}` : null}
      </p>
      {period.annulled ? <StatusBadge tone="muted" label="Anulado" /> : null}
      <span className={cn("text-right font-mono text-sm tabular-nums", struck)}>
        {period.amount == null ? "Sin costo" : formatPen(period.amount)}
      </span>
      <p className="w-full text-xs text-muted-foreground">
        Del {calendarDateLabel(period.coversFrom)} al {calendarDateLabel(period.coversUntil)}
        {period.operationNumber ? <span className="wrap-anywhere"> · operación {period.operationNumber}</span> : null}
      </p>
    </li>
  );
}
