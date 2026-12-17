import { Fragment } from "react";
import { Link } from "react-router-dom";
import { ArrowLeft, ChevronRight } from "lucide-react";

export interface Crumb {
  label: string;
  /** Ruta del paso. El último paso es la página actual y no lleva enlace aunque se pase. */
  to?: string;
}

/**
 * Migas de ubicación ("Pacientes › Ficha del paciente"). Genérico de `core/components`: no conoce ningún dominio.
 * El primer paso lleva una flecha atrás (es a donde se vuelve); el último es la página actual (`aria-current`), sin
 * enlace. Los separadores son decorativos y el lector de pantalla no los lee.
 */
export function Breadcrumbs({ items }: { items: Crumb[] }) {
  return (
    <nav aria-label="Ubicación">
      <ol className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm">
        {items.map((item, index) => {
          const current = index === items.length - 1;
          return (
            <Fragment key={item.label}>
              {index > 0 ? (
                <li aria-hidden="true" className="text-muted-foreground">
                  <ChevronRight className="size-3.5" />
                </li>
              ) : null}
              <li>
                {current || !item.to ? (
                  <span aria-current={current ? "page" : undefined} className="font-medium">
                    {item.label}
                  </span>
                ) : (
                  <Link
                    to={item.to}
                    className="inline-flex min-h-11 items-center gap-1.5 rounded-md text-muted-foreground transition-colors hover:text-foreground focus-visible:outline-hidden focus-visible:ring-2 focus-visible:ring-ring"
                  >
                    {index === 0 ? <ArrowLeft aria-hidden="true" className="size-4" /> : null}
                    {item.label}
                  </Link>
                )}
              </li>
            </Fragment>
          );
        })}
      </ol>
    </nav>
  );
}
