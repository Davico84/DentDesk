import type { PaymentResponse } from "@/modules/core/services/generated/model";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import { Button } from "@/modules/core/ui/button";
import { cn } from "@/modules/core/utils/cn";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { methodDetail } from "../utils/billingDisplay";
import { PaymentAnnulmentNote } from "./PaymentAnnulmentNote";

/**
 * Pago de la cuenta. Se distingue del cargo por su texto y su signo, no solo por el color. "Anular" aparece solo si el
 * servidor dice que quien mira puede hacerlo (`annullable`); la regla no se repite aquí.
 * El detalle ocupa todo el ancho bajo el monto; los botones van al final en el celular y junto al monto en pantallas anchas.
 * El monto reserva el mismo ancho que en `ChargeRow` para que "Anulado" caiga siempre en la misma columna.
 */
export function PaymentRow({
  payment,
  onReceipt,
  onAnnul,
}: {
  payment: PaymentResponse;
  onReceipt: () => void;
  onAnnul: () => void;
}) {
  const annulled = Boolean(payment.annulment);
  const amount = formatPen(payment.amount);
  return (
    <li className="flex flex-wrap items-center gap-x-3 gap-y-0.5 px-4 py-3">
      <p className="min-w-0 flex-1 text-xs font-medium text-muted-foreground">Pago</p>
      {annulled ? <StatusBadge tone="muted" label="Anulado" /> : null}
      <span
        className={cn("min-w-[13ch] text-right font-mono text-sm tabular-nums", annulled ? "text-muted-foreground line-through" : "text-success")}
      >
        − {amount}
      </span>
      <div className="w-full sm:order-last">
        <p className={cn("wrap-anywhere font-medium", annulled && "text-muted-foreground line-through")}>
          {methodDetail(payment)}
        </p>
        <p className="text-xs text-muted-foreground">
          {calendarDateLabel(payment.paidOn)} · {payment.registeredByName}
        </p>
        {payment.annulment ? <PaymentAnnulmentNote annulment={payment.annulment} /> : null}
      </div>
      <div className="flex gap-1 max-sm:w-full max-sm:justify-end sm:-my-2">
        <Button variant="ghost" size="sm" onClick={onReceipt} aria-label={`Constancia del pago de ${amount}`}>
          Constancia
        </Button>
        {payment.annullable ? (
          <Button variant="ghost" size="sm" onClick={onAnnul} aria-label={`Anular el pago de ${amount}`}>
            Anular
          </Button>
        ) : null}
      </div>
    </li>
  );
}
