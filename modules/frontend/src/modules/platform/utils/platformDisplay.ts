import type {
  PlatformOrganizationSubscriptionResponse,
  PlatformSubscriptionDetailResponse,
  PlatformSubscriptionPeriodResponse,
} from "@/modules/core/services/generated/model";
import { normalizeForSearch } from "@/modules/core/utils/search";

/** Clínicas cuyo nombre o `slug` contienen lo escrito, sin tildes ni mayúsculas. Conserva el orden del servidor. */
export function filterClinics(
  clinics: PlatformOrganizationSubscriptionResponse[],
  query: string,
): PlatformOrganizationSubscriptionResponse[] {
  const needle = normalizeForSearch(query);
  if (!needle) return clinics;
  return clinics.filter(
    (clinic) => normalizeForSearch(clinic.name).includes(needle) || normalizeForSearch(clinic.slug).includes(needle),
  );
}

/** "16 días", "1 día", "Último día" o "Vencida hace 7 días": `daysLeft` es 0 el último día cubierto y negativo después. */
export function remainingLabel(daysLeft: number): string {
  if (daysLeft === 0) return "Último día";
  if (daysLeft > 0) return daysLeft === 1 ? "1 día" : `${daysLeft} días`;
  const ago = Math.abs(daysLeft);
  return ago === 1 ? "Vencida hace 1 día" : `Vencida hace ${ago} días`;
}

export function periodKindLabel(period: PlatformSubscriptionPeriodResponse): string {
  return period.kind === "PAYMENT" ? "Pago" : "Cortesía";
}

/**
 * El único periodo que se puede anular: el último sin anular (spec subscriptions, "Anular un periodo mal registrado").
 * El servidor lo vuelve a comprobar y responde `409 subscription-period-not-last` si ya no lo es.
 */
export function annullablePeriodId(periods: PlatformSubscriptionPeriodResponse[]): number | undefined {
  return periods
    .filter((period) => !period.annulment)
    .reduce<PlatformSubscriptionPeriodResponse | undefined>(
      (latest, period) => (!latest || period.coversFrom > latest.coversFrom ? period : latest),
      undefined,
    )?.id;
}

export type CoverageKind = "trial" | "payment" | "courtesy" | "gap" | "grace" | "readOnly";

export interface CoverageSegment {
  kind: CoverageKind;
  from: string;
  until: string;
  days: number;
}

const DAY_MS = 86_400_000;
const toDay = (date: string) => Date.parse(`${date}T00:00:00Z`) / DAY_MS;
const fromDay = (day: number) => new Date(day * DAY_MS).toISOString().slice(0, 10);

/** Duración de la prueba al dar de alta, solo para **dibujar** su tramo: la regla la aplica el servidor. */
const TRIAL_DAYS = 30;

/**
 * Los tramos de la cinta de cobertura, en orden: prueba, periodos vigentes (con los huecos sin cobertura entre ellos),
 * la gracia y, si ya empezó, el solo lectura hasta hoy. Todas las fechas de corte vienen del servidor
 * (`trialEndsOn`, `coversFrom/Until`, `coveredUntil`, `readOnlyFrom`): aquí no se decide qué cubre qué, solo se
 * mide para dibujar (add-platform-console design.md D8).
 */
export function coverageSegments(detail: PlatformSubscriptionDetailResponse, today: string): CoverageSegment[] {
  const segments: CoverageSegment[] = [];
  const push = (kind: CoverageKind, start: number, end: number) => {
    if (end < start) return;
    segments.push({ kind, from: fromDay(start), until: fromDay(end), days: end - start + 1 });
  };

  const trialEnd = toDay(detail.status.trialEndsOn);
  push("trial", trialEnd - TRIAL_DAYS + 1, trialEnd);
  let cursor = trialEnd + 1;

  const active = detail.periods
    .filter((period) => !period.annulment)
    .sort((a, b) => a.coversFrom.localeCompare(b.coversFrom));
  for (const period of active) {
    const start = toDay(period.coversFrom);
    const end = toDay(period.coversUntil);
    if (start > cursor) push("gap", cursor, start - 1);
    push(period.kind === "PAYMENT" ? "payment" : "courtesy", Math.max(start, cursor), end);
    cursor = Math.max(cursor, end + 1);
  }

  const readOnlyFrom = toDay(detail.status.readOnlyFrom);
  push("grace", toDay(detail.status.coveredUntil) + 1, readOnlyFrom - 1);
  const now = toDay(today);
  if (now >= readOnlyFrom) push("readOnly", readOnlyFrom, now);
  return segments;
}

export const COVERAGE_LABEL: Record<CoverageKind, string> = {
  trial: "Prueba",
  payment: "Pago",
  courtesy: "Cortesía",
  gap: "Sin cobertura",
  grace: "Gracia",
  readOnly: "Solo lectura",
};
