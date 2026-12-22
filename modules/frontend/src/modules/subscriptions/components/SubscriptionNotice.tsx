import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import { TriangleAlert } from "lucide-react";
import { PATHS } from "@/routes/paths";

/** Franja de aviso sobre el contenido. Se oculta al imprimir: no es parte de ningún documento. */
export function SubscriptionNotice({ children, withLink }: { children: ReactNode; withLink: boolean }) {
  return (
    <section aria-label="Aviso de suscripción" className="border-b border-warning/40 bg-warning/10 print:hidden">
      <div className="mx-auto flex w-full max-w-5xl flex-wrap items-center gap-x-3 gap-y-1 px-4 py-2.5 text-sm sm:px-6">
        <TriangleAlert aria-hidden="true" className="size-4 shrink-0 text-warning" />
        <p role="status" className="min-w-0 flex-1 text-foreground">
          {children}
        </p>
        {withLink ? (
          <Link
            to={PATHS.SUBSCRIPTION}
            className="inline-flex min-h-11 items-center rounded-sm font-medium underline underline-offset-4 transition-colors hover:text-primary focus-visible:outline-hidden focus-visible:ring-2 focus-visible:ring-ring max-sm:w-full max-sm:pl-7"
          >
            Ver suscripción
          </Link>
        ) : null}
      </div>
    </section>
  );
}
