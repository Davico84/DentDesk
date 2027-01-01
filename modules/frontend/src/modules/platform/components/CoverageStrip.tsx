import type { PlatformSubscriptionDetailResponse } from "@/modules/core/services/generated/model";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { cn } from "@/modules/core/utils/cn";
import { COVERAGE_LABEL, coverageSegments, type CoverageKind } from "../utils/platformDisplay";

const TONE: Record<CoverageKind, string> = {
  trial: "bg-secondary text-secondary-foreground",
  payment: "bg-primary/15 text-primary",
  // Rayas tenues: se distinguen del pago sin cruzar la etiqueta, que va sobre su propio fondo (auditoría 3.11).
  courtesy:
    "bg-[repeating-linear-gradient(135deg,color-mix(in_srgb,var(--color-primary)_35%,transparent)_0_1px,transparent_1px_7px)] bg-primary/5 text-primary",
  gap: "bg-muted text-muted-foreground",
  grace: "bg-warning/15 text-foreground",
  readOnly: "bg-destructive/10 text-destructive",
};

/**
 * La cinta de cobertura (firma visual del detalle, dirección aprobada en la tarea 2.4): de un vistazo, qué cubrió la
 * prueba, cada pago y cada cortesía, y dónde empiezan la gracia y el solo lectura. Cada tramo mide lo que duran sus
 * días; las fechas de corte vienen todas del servidor. Para el lector de pantalla, la misma información en una lista.
 */
export function CoverageStrip({ detail }: { detail: PlatformSubscriptionDetailResponse }) {
  const segments = coverageSegments(detail, clinicToday());
  if (segments.length === 0) return null;
  const first = segments[0];
  const last = segments[segments.length - 1];

  return (
    <section aria-labelledby="coverage-title" className="flex flex-col gap-2">
      <h2 id="coverage-title" className="text-sm font-medium text-muted-foreground">
        Cobertura
      </h2>
      <ol className="flex h-9 overflow-hidden rounded-lg border" aria-label="Tramos de cobertura">
        {segments.map((segment) => (
          <li
            key={`${segment.kind}-${segment.from}`}
            style={{ flexGrow: segment.days }}
            className={cn("flex min-w-1 basis-0 items-center overflow-hidden px-2 text-xs font-medium", TONE[segment.kind])}
          >
            <span className={cn("truncate", segment.kind === "courtesy" && "rounded-sm bg-card px-1")}>
              {COVERAGE_LABEL[segment.kind]}
              <span className="sr-only">
                {" "}
                del {calendarDateLabel(segment.from)} al {calendarDateLabel(segment.until)}
              </span>
            </span>
          </li>
        ))}
      </ol>
      <div aria-hidden="true" className="flex justify-between gap-4 text-xs tabular-nums text-muted-foreground">
        <span>{calendarDateLabel(first.from)}</span>
        <span>Cubierta hasta {calendarDateLabel(detail.status.coveredUntil)}</span>
        <span>{calendarDateLabel(last.until)}</span>
      </div>
    </section>
  );
}
