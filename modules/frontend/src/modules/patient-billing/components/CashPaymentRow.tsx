import { Link } from "react-router-dom";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import type { CashPaymentResponse } from "@/modules/core/services/generated/model";
import { cn } from "@/modules/core/utils/cn";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { patientAccountPath } from "@/routes/paths";
import { clinicTimeLabel, methodDetail } from "../utils/billingDisplay";
import { PaymentAnnulmentNote } from "./PaymentAnnulmentNote";

/**
 * Un pago en la caja: paciente, estado y monto arriba; el detalle debajo, a todo el ancho, para no partirlo en el
 * celular. `showDate` agrega su fecha: hace falta cuando no es el día que se está mirando.
 * El monto reserva su ancho (hasta "S/ 9,999.99") para que "Anulado" caiga en la misma columna en todas las filas.
 */
export function CashPaymentRow({ payment, showDate = false }: { payment: CashPaymentResponse; showDate?: boolean }) {
  const annulled = Boolean(payment.annulment);
  const time = clinicTimeLabel(payment.registeredAt);
  return (
    <li className="flex flex-wrap items-start gap-x-3 gap-y-0.5 px-4 py-3">
      <div className="min-w-0 flex-1">
        <Link
          to={patientAccountPath(payment.patientId)}
          className="wrap-anywhere font-medium underline-offset-4 hover:underline focus-visible:underline"
        >
          {payment.patientName}
        </Link>
      </div>
      {annulled ? <StatusBadge tone="muted" label="Anulado" /> : null}
      <span className={cn("min-w-[11ch] text-right font-mono text-sm tabular-nums", annulled && "text-muted-foreground line-through")}>
        {formatPen(payment.amount)}
      </span>
      <div className="w-full">
        <p className="wrap-anywhere text-sm">{methodDetail(payment)}</p>
        <p className="text-xs text-muted-foreground">
          {showDate ? `${calendarDateLabel(payment.paidOn)}, ${time}` : time} · {payment.registeredByName}
        </p>
        {payment.annulment ? <PaymentAnnulmentNote annulment={payment.annulment} /> : null}
      </div>
    </li>
  );
}
