import type {
  SubscriptionStatusResponse,
  SubscriptionStatusResponseState,
} from "@/modules/core/services/generated/model";
import type { StatusTone } from "@/modules/core/components/StatusBadge";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";

export const STATE_BADGE: Record<SubscriptionStatusResponseState, { label: string; tone: StatusTone }> = {
  TRIAL: { label: "En prueba", tone: "success" },
  ACTIVE: { label: "Al día", tone: "success" },
  GRACE: { label: "Vencida", tone: "warning" },
  READ_ONLY: { label: "Solo lectura", tone: "muted" },
};

/** "Quedan 5 días", "Queda 1 día" o "Termina hoy", a partir de los días que calcula el servidor. */
export function daysLeftLabel(daysLeft: number): string {
  if (daysLeft <= 0) return "Termina hoy";
  return daysLeft === 1 ? "Queda 1 día" : `Quedan ${daysLeft} días`;
}

/**
 * Qué pasa con la clínica y desde cuándo, en una frase. Todas las fechas vienen del servidor: aquí no se calcula ningún
 * plazo (add-subscriptions D7).
 */
export function describeStatus(status: SubscriptionStatusResponse): string {
  const readOnlyFrom = calendarDateLabel(status.readOnlyFrom);
  switch (status.state) {
    case "GRACE":
      return `Todo sigue funcionando, pero desde el ${readOnlyFrom} la clínica quedará en solo lectura.`;
    case "READ_ONLY":
      return "Puedes consultar e imprimir todo, pero no registrar cambios hasta renovar.";
    default:
      return `Si no se renueva, desde el ${readOnlyFrom} la clínica quedará en solo lectura: se podrá consultar e imprimir todo, pero no registrar cambios.`;
  }
}
