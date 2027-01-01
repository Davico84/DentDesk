import { useState } from "react";
import type { SubscriptionPlanResponse } from "@/modules/core/services/generated/model";
import { PageContainer } from "@/modules/core/components/PageContainer";
import { usePlans } from "../hooks/usePlatformApi";
import { ClinicListSkeleton } from "./ClinicListSkeleton";
import { PlanPriceDialog } from "./PlanPriceDialog";
import { PlanPriceRow } from "./PlanPriceRow";
import { PlatformLoadError } from "./PlatformLoadError";

/** Precios de lista de los planes. Cambiar uno no toca los pagos ya registrados. */
export function PlanPrices() {
  const plans = usePlans();
  const [editing, setEditing] = useState<SubscriptionPlanResponse | null>(null);

  return (
    <PageContainer>
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Precios</h1>
        <p className="text-sm text-muted-foreground">
          El precio de lista mensual de cada plan. Lo ve la clínica y precarga el registro de un pago.
        </p>
      </div>
      <div className="overflow-hidden rounded-2xl border bg-card shadow-xs">
        {plans.isLoading ? (
          <ClinicListSkeleton />
        ) : plans.isError ? (
          <PlatformLoadError what="los planes" onRetry={() => void plans.refetch()} />
        ) : (
          <ul className="divide-y" aria-label="Planes">
            {(plans.data ?? []).map((plan) => (
              <PlanPriceRow key={plan.code} plan={plan} onEdit={setEditing} />
            ))}
          </ul>
        )}
      </div>
      <PlanPriceDialog plan={editing} onOpenChange={(open) => !open && setEditing(null)} />
    </PageContainer>
  );
}
