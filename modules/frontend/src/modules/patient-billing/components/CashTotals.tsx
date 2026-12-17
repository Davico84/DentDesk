import { Banknote, CreditCard, Landmark, Smartphone, type LucideIcon } from "lucide-react";
import type { CashRegisterResponse, PaymentResponseMethod } from "@/modules/core/services/generated/model";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { METHOD_LABEL } from "../utils/billingDisplay";

const METHOD_ICON: Record<PaymentResponseMethod, LucideIcon> = {
  CASH: Banknote,
  YAPE: Smartphone,
  PLIN: Smartphone,
  TRANSFER: Landmark,
  CARD: CreditCard,
};

const countLabel = (count: number) => `${count} ${count === 1 ? "pago" : "pagos"}`;

/** Total del día y, por cada medio usado, su monto y cuántos pagos suma. Los anulados no cuentan en ninguno. */
export function CashTotals({ register }: { register: CashRegisterResponse }) {
  const valid = register.payments.filter((payment) => !payment.annulment);
  return (
    <section aria-label="Totales del día" className="overflow-hidden rounded-2xl border bg-card shadow-xs">
      <div className="flex flex-col sm:flex-row">
        <dl className="flex flex-col justify-center bg-accent px-5 py-4 text-accent-foreground sm:min-w-56">
          <dt className="text-sm font-medium">Total del día</dt>
          <dd>
            <span className="block font-mono text-3xl font-bold tabular-nums">{formatPen(register.total)}</span>
            <span className="text-xs">{countLabel(valid.length)}</span>
          </dd>
        </dl>
        {register.totalsByMethod.length > 0 ? (
          <dl className="grid flex-1 grid-cols-2 gap-3 p-4 sm:grid-cols-[repeat(auto-fill,minmax(10rem,1fr))]">
            {register.totalsByMethod.map(({ method, total }) => {
              const Icon = METHOD_ICON[method];
              return (
                <div key={method} className="min-w-0 rounded-xl border px-3 py-2.5">
                  <dt className="flex items-center gap-2 text-sm text-muted-foreground">
                    <Icon className="size-4 shrink-0" aria-hidden="true" />
                    {METHOD_LABEL[method]}
                  </dt>
                  <dd className="mt-1">
                    <span className="block font-mono text-base font-semibold tabular-nums sm:text-lg">
                      {formatPen(total)}
                    </span>
                    <span className="text-xs text-muted-foreground">
                      {countLabel(valid.filter((payment) => payment.method === method).length)}
                    </span>
                  </dd>
                </div>
              );
            })}
          </dl>
        ) : null}
      </div>
    </section>
  );
}
