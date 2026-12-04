import { Link } from "react-router-dom";
import { ArrowLeft, Printer } from "lucide-react";
import { Button } from "@/modules/core/ui/button";
import { buttonVariants } from "@/modules/core/ui/button-variants";

/**
 * Barra del documento del presupuesto: no se imprime. "Imprimir" abre el diálogo del navegador solo cuando se aprieta,
 * con el documento ya a la vista (design.md D1): nunca al montar, para no imprimir una página a medio cargar.
 */
export function BudgetToolbar({ backTo, canPrint }: { backTo: string; canPrint: boolean }) {
  return (
    <div className="mx-auto mb-6 flex w-full max-w-[210mm] flex-wrap items-center justify-between gap-3 rounded-xl border bg-card p-3 text-card-foreground print:hidden">
      <Link to={backTo} className={buttonVariants({ variant: "ghost", size: "sm" })}>
        <ArrowLeft className="mr-1 size-4" aria-hidden="true" />
        Volver al plan
      </Link>
      {canPrint ? (
        <div className="flex flex-wrap items-center gap-3">
          <p className="text-xs text-muted-foreground">
            En el diálogo, desactiva los encabezados y pies de página del navegador.
          </p>
          <Button size="sm" onClick={() => window.print()}>
            <Printer className="mr-1 size-4" aria-hidden="true" />
            Imprimir
          </Button>
        </div>
      ) : null}
    </div>
  );
}
