import { formatPen } from "@/modules/core/utils/money";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";

/**
 * El eco del pago antes de guardarlo: la clínica en grande sobre la franja de la consola, para no registrarlo en la
 * equivocada, y debajo monto, meses, plan, número de operación y fecha de la transferencia.
 */
export function PaymentConfirmation({
  clinicName,
  slug,
  amount,
  months,
  planName,
  operationNumber,
  transferredOn,
}: {
  clinicName: string;
  slug: string;
  amount: number;
  months: number;
  planName: string;
  operationNumber: string;
  transferredOn: string;
}) {
  const rows: [string, string][] = [
    ["Monto", formatPen(amount)],
    ["Meses", String(months)],
    ["Plan", planName],
    ["N.º de operación", operationNumber],
    ["Transferido", calendarDateLabel(transferredOn)],
  ];
  return (
    <div className="overflow-hidden rounded-lg border">
      <div className="bg-console px-4 py-3 text-console-foreground">
        <p className="text-lg font-bold leading-tight wrap-anywhere">{clinicName}</p>
        <p className="font-mono text-xs text-console-foreground/70">{slug}</p>
      </div>
      <dl className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-4 gap-y-2 px-4 py-3 text-sm">
        {rows.map(([label, value]) => (
          <div key={label} className="contents">
            <dt className="text-muted-foreground">{label}</dt>
            <dd className="text-right font-semibold tabular-nums wrap-anywhere">{value}</dd>
          </div>
        ))}
      </dl>
    </div>
  );
}
