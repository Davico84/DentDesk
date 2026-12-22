import { ReceiptText } from "lucide-react";
import type { SubscriptionPeriodResponse } from "@/modules/core/services/generated/model";
import { DataState } from "@/modules/core/components/DataState";
import { SubscriptionPeriodRow } from "./SubscriptionPeriodRow";

/** Los periodos de la clínica, del más reciente al más antiguo (el orden lo da el servidor). */
export function SubscriptionPeriods({ periods }: { periods: SubscriptionPeriodResponse[] }) {
  return (
    <section className="flex flex-col gap-3">
      <h2 id="subscription-periods" className="text-base font-semibold">
        Pagos y cortesías
      </h2>
      <div className="overflow-hidden rounded-2xl border bg-card shadow-xs">
        {periods.length === 0 ? (
          <DataState
            icon={ReceiptText}
            title="Aún no hay pagos"
            description="Cuando registremos un pago de tu clínica, aparecerá aquí con sus fechas."
          />
        ) : (
          <ul className="divide-y" aria-labelledby="subscription-periods">
            {periods.map((period) => (
              <SubscriptionPeriodRow key={period.id} period={period} />
            ))}
          </ul>
        )}
      </div>
    </section>
  );
}
