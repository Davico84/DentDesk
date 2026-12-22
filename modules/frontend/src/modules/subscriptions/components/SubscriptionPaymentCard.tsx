import type { SubscriptionPlanOfferResponse } from "@/modules/core/services/generated/model";
import { SupportRow } from "@/modules/core/components/SupportRow";
import { supportContact } from "@/modules/core/config/supportContact";
import { formatPen } from "@/modules/core/utils/money";

/**
 * Cómo pagar: el precio de cada plan y a quién escribir. Los datos de la cuenta los da Dentdesk por ese canal; aquí no se
 * publican (add-subscriptions D9). Un plan sin precio invita a consultarlo, nunca se muestra como gratuito.
 */
export function SubscriptionPaymentCard({ plans }: { plans: SubscriptionPlanOfferResponse[] }) {
  return (
    <section className="flex flex-col gap-4 rounded-2xl border bg-card p-5 shadow-xs" aria-labelledby="how-to-pay">
      <div>
        <h2 id="how-to-pay" className="text-sm font-semibold">
          Cómo pagar
        </h2>
        <p className="mt-1 text-sm text-muted-foreground">
          El pago es por transferencia. Escríbenos y te damos los datos; al confirmarlo, tu clínica queda cubierta de
          inmediato.
        </p>
      </div>
      <ul className="divide-y" aria-label="Planes disponibles">
        {plans.map((plan) => (
          <li key={plan.code} className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1 py-2.5 text-sm">
            <span className="font-medium">Plan {plan.name}</span>
            {plan.listPrice == null ? (
              <span className="text-muted-foreground">Consulta el precio</span>
            ) : (
              <span>
                <span className="font-mono font-semibold tabular-nums">{formatPen(plan.listPrice)}</span> al mes
              </span>
            )}
          </li>
        ))}
      </ul>
      <SupportRow {...supportContact} lead="Escríbenos para pagar" />
    </section>
  );
}
