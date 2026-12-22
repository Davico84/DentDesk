import { AlertCircle } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { PageContainer } from "@/modules/core/components/PageContainer";
import { useSubscriptionDetail } from "../hooks/useSubscriptionApi";
import { SubscriptionPaymentCard } from "./SubscriptionPaymentCard";
import { SubscriptionPeriods } from "./SubscriptionPeriods";
import { SubscriptionSkeleton } from "./SubscriptionSkeleton";
import { SubscriptionStatusCard } from "./SubscriptionStatusCard";

/** La suscripción de la clínica a Dentdesk, solo para su `ADMIN` (add-subscriptions D9). Se abre también en solo lectura. */
export function SubscriptionOverview() {
  const { data, isError } = useSubscriptionDetail();
  return (
    <PageContainer>
      <header>
        <h1 className="text-2xl font-bold tracking-tight">Suscripción</h1>
        <p className="mt-1 text-sm text-muted-foreground">Lo que tu clínica paga por usar Dentdesk.</p>
      </header>
      {data ? (
        <>
          <SubscriptionStatusCard status={data.status} />
          <SubscriptionPaymentCard plans={data.plans} />
          <SubscriptionPeriods periods={data.periods} />
        </>
      ) : isError ? (
        <div className="rounded-2xl border bg-card shadow-xs">
          <DataState
            icon={AlertCircle}
            variant="destructive"
            title="No pudimos cargar tu suscripción"
            description="Revisa tu conexión e inténtalo de nuevo en un momento."
          />
        </div>
      ) : (
        <SubscriptionSkeleton />
      )}
    </PageContainer>
  );
}
