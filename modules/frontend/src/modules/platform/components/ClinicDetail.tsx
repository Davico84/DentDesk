import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { ChevronLeft } from "lucide-react";
import type { PlatformSubscriptionPeriodResponse } from "@/modules/core/services/generated/model";
import { PageContainer } from "@/modules/core/components/PageContainer";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import { Button } from "@/modules/core/ui/button";
import { getApiProblem } from "@/modules/core/utils/apiError";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { stateBadge } from "@/modules/subscriptions/utils/subscriptionDisplay";
import { PATHS } from "@/routes/paths";
import { useClinicSubscription } from "../hooks/usePlatformApi";
import { annullablePeriodId } from "../utils/platformDisplay";
import { AnnulPeriodDialog } from "./AnnulPeriodDialog";
import { ClinicDetailSkeleton } from "./ClinicDetailSkeleton";
import { ClinicNotFound } from "./ClinicNotFound";
import { CourtesyDialog } from "./CourtesyDialog";
import { CoverageStrip } from "./CoverageStrip";
import { PaymentDialog } from "./PaymentDialog";
import { PeriodEntry } from "./PeriodEntry";
import { PlatformLoadError } from "./PlatformLoadError";

/**
 * Detalle de una clínica: estado, la cinta de cobertura y el historial de periodos (del más reciente al más antiguo),
 * con las acciones de registrar un pago, dar cortesía y anular el último vigente.
 */
export function ClinicDetail() {
  const organizationId = Number(useParams().id);
  const subscription = useClinicSubscription(organizationId);
  const [paying, setPaying] = useState(false);
  const [gifting, setGifting] = useState(false);
  const [annulling, setAnnulling] = useState<PlatformSubscriptionPeriodResponse | null>(null);

  const back = (
    <Link
      to={PATHS.PLATFORM_CLINICS}
      className="inline-flex min-h-10 w-fit items-center gap-1 rounded-md text-sm text-muted-foreground transition-colors hover:text-foreground focus-visible:outline-hidden focus-visible:ring-2 focus-visible:ring-ring"
    >
      <ChevronLeft aria-hidden className="size-4" />
      Clínicas
    </Link>
  );

  if (subscription.isLoading) {
    return (
      <PageContainer>
        {back}
        <ClinicDetailSkeleton />
      </PageContainer>
    );
  }
  if (subscription.isError || !subscription.data) {
    const notFound = !Number.isFinite(organizationId) || getApiProblem(subscription.error)?.status === 404;
    return (
      <PageContainer>
        {back}
        {notFound ? (
          <ClinicNotFound />
        ) : (
          <PlatformLoadError what="la clínica" onRetry={() => void subscription.refetch()} />
        )}
      </PageContainer>
    );
  }

  const detail = subscription.data;
  const clinic = { organizationId: detail.organizationId, name: detail.name, slug: detail.slug };
  const badge = stateBadge(detail.status);
  const annullable = annullablePeriodId(detail.periods);

  return (
    <PageContainer>
      {back}
      <div className="flex flex-wrap items-start gap-4">
        <div className="min-w-0 flex-1">
          <h1 className="text-2xl font-bold tracking-tight wrap-anywhere">{detail.name}</h1>
          <p className="font-mono text-sm text-muted-foreground">{detail.slug}</p>
        </div>
        <div className="flex w-full gap-2 sm:w-auto">
          <Button variant="outline" className="flex-1 sm:flex-none" onClick={() => setGifting(true)}>
            Dar cortesía
          </Button>
          <Button className="flex-1 sm:flex-none" onClick={() => setPaying(true)}>
            Registrar pago
          </Button>
        </div>
      </div>
      <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted-foreground">
        <StatusBadge tone={badge.tone} label={badge.label} />
        <span>
          Cubierta hasta el {calendarDateLabel(detail.status.coveredUntil)} · solo lectura desde el{" "}
          {calendarDateLabel(detail.status.readOnlyFrom)}
        </span>
      </p>
      <CoverageStrip detail={detail} />
      <section aria-labelledby="periods-title" className="flex flex-col gap-2">
        <h2 id="periods-title" className="text-sm font-medium text-muted-foreground">
          Periodos
        </h2>
        {detail.periods.length === 0 ? (
          <p className="rounded-2xl border bg-card px-4 py-6 text-sm text-muted-foreground">
            Sin pagos ni cortesías todavía.
          </p>
        ) : (
          <ul className="divide-y overflow-hidden rounded-2xl border bg-card shadow-xs" aria-label="Periodos">
            {detail.periods.map((period) => (
              <PeriodEntry
                key={period.id}
                period={period}
                onAnnul={period.id === annullable ? setAnnulling : undefined}
              />
            ))}
          </ul>
        )}
        {annullable !== undefined ? (
          <p className="text-xs text-muted-foreground">Solo el último periodo vigente se puede anular.</p>
        ) : null}
      </section>
      <PaymentDialog clinic={clinic} open={paying} onOpenChange={setPaying} />
      <CourtesyDialog clinic={clinic} open={gifting} onOpenChange={setGifting} />
      <AnnulPeriodDialog clinic={clinic} period={annulling} onOpenChange={(open) => !open && setAnnulling(null)} />
    </PageContainer>
  );
}
