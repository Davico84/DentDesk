import type { SubscriptionStatusResponse } from "@/modules/core/services/generated/model";
import { InfoCard, InfoRow } from "@/modules/core/components/InfoCard";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { daysLeftLabel, describeStatus, STATE_BADGE } from "../utils/subscriptionDisplay";

/** Cómo está la clínica hoy: estado, hasta cuándo está cubierta, con qué plan y qué pasa después. */
export function SubscriptionStatusCard({ status }: { status: SubscriptionStatusResponse }) {
  const badge = STATE_BADGE[status.state];
  const covered = status.state === "TRIAL" || status.state === "ACTIVE";
  const trialThenPaid = status.state === "TRIAL" && status.coveredUntil > status.trialEndsOn;
  const noPlan = status.state === "TRIAL" ? "Prueba gratis, con todos los módulos" : "Sin plan contratado";
  return (
    <InfoCard
      title="Estado"
      ruled
      badge={<StatusBadge tone={badge.tone} label={badge.label} />}
      footer={<p className="text-muted-foreground">{describeStatus(status)}</p>}
    >
      <InfoRow label="Plan" value={status.planName ?? noPlan} />
      {trialThenPaid ? <InfoRow label="Fin de la prueba" value={calendarDateLabel(status.trialEndsOn)} /> : null}
      <InfoRow label={covered ? "Cubierta hasta" : "Venció el"} value={calendarDateLabel(status.coveredUntil)} />
      {covered ? <InfoRow label="Tiempo restante" value={daysLeftLabel(status.daysLeft)} /> : null}
    </InfoCard>
  );
}
