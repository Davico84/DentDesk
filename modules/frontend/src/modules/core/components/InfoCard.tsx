import { createContext, useContext, type ReactNode } from "react";
import type { LucideIcon } from "lucide-react";
import { cn } from "@/modules/core/utils/cn";

interface InfoLayout {
  /** Filas separadas por línea, etiqueta y valor en dos columnas alineadas a la izquierda. */
  ruled: boolean;
  /** Desde un contenedor ancho, las filas se reparten en tres columnas (etiqueta sobre valor). */
  columns: 1 | 3;
  emptyLabel: string;
}

const DEFAULT_LAYOUT: InfoLayout = { ruled: false, columns: 1, emptyLabel: "—" };

/** La tarjeta comparte su forma con sus filas, así no se repite la prop en cada `InfoRow`. */
const InfoLayoutContext = createContext<InfoLayout>(DEFAULT_LAYOUT);

/**
 * Tarjeta de "etiqueta → valor" para vistas de detalle (consulta de una ficha). Componente genérico de
 * `core/components`: no conoce ningún dominio. Sin props opcionales se ve como siempre; con ellas toma la forma de la
 * ficha del paciente (`update-patient-detail-layout` D6): ícono en el título, una marca a la derecha (`badge`), filas
 * con línea (`ruled`), tres columnas (`columns`), un texto propio para el dato vacío (`emptyLabel`), un pie
 * (`footer`) y el nivel del título (`headingLevel`). `bare` quita el borde y el fondo para ir dentro de un `InfoGroup`.
 */
export function InfoCard({
  title,
  icon: Icon,
  badge,
  ruled = false,
  columns = 1,
  bare = false,
  emptyLabel = DEFAULT_LAYOUT.emptyLabel,
  footer,
  headingLevel = "h2",
  children,
}: {
  title: string;
  /** `h3` cuando la tarjeta va bajo un título de sección de la página. */
  headingLevel?: "h2" | "h3";
  icon?: LucideIcon;
  badge?: ReactNode;
  ruled?: boolean;
  columns?: 1 | 3;
  bare?: boolean;
  emptyLabel?: string;
  /** Contenido bajo las filas (una nota, una acción). */
  footer?: ReactNode;
  children: ReactNode;
}) {
  const Heading = headingLevel;
  return (
    <section className={cn("@container min-w-0 p-5", !bare && "rounded-2xl border bg-card shadow-xs")}>
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <Heading className="flex items-center gap-2.5 text-sm font-semibold">
          {Icon ? <Icon aria-hidden="true" className="size-4 text-muted-foreground" /> : null}
          {title}
        </Heading>
        {badge}
      </div>
      <InfoLayoutContext.Provider value={{ ruled, columns, emptyLabel }}>
        <dl
          className={cn(
            "flex flex-col text-sm",
            ruled ? "divide-y" : "gap-2.5",
            columns === 3 && "@3xl:grid @3xl:grid-cols-3 @3xl:divide-x @3xl:divide-y-0",
          )}
        >
          {children}
        </dl>
      </InfoLayoutContext.Provider>
      {footer ? <div className={cn("mt-3 text-sm", ruled && "border-t pt-3")}>{footer}</div> : null}
    </section>
  );
}

/** Fila etiqueta → valor; muestra `emptyLabel` (por defecto "—", o el de su tarjeta) cuando el dato está vacío. */
export function InfoRow({ label, value, emptyLabel }: { label: string; value?: string | null; emptyLabel?: string }) {
  const layout = useContext(InfoLayoutContext);
  const shown = value && value.length > 0 ? value : (emptyLabel ?? layout.emptyLabel);

  if (!layout.ruled) {
    return (
      <div className="flex justify-between gap-4">
        <dt className="text-muted-foreground">{label}</dt>
        <dd className="text-right font-medium">{shown}</dd>
      </div>
    );
  }
  return (
    <div
      className={cn(
        "grid grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)] gap-4 py-2.5",
        layout.columns === 3 && "@3xl:flex @3xl:flex-col @3xl:gap-1 @3xl:px-4 @3xl:first:pl-0",
      )}
    >
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="break-words font-medium">{shown}</dd>
    </div>
  );
}

/**
 * Recuadro que reúne dos `InfoCard bare` (p. ej. "Datos personales" y "Contacto"): lado a lado, partidos por una
 * línea, cuando el contenedor es ancho; uno bajo otro antes. Con un solo hijo ocupa todo el ancho.
 */
export function InfoGroup({ children }: { children: ReactNode }) {
  return (
    <div className="@container rounded-2xl border bg-card shadow-xs">
      <div className="grid divide-y @3xl:auto-cols-fr @3xl:grid-flow-col @3xl:divide-x @3xl:divide-y-0">{children}</div>
    </div>
  );
}
