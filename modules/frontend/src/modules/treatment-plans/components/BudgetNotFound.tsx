import { FileX } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";

/**
 * El presupuesto pedido no se puede imprimir (design.md D2): el plan no existe, es de otro paciente, o está en borrador
 * o anulado (p. ej. una URL escrita a mano). El documento nunca muestra un presupuesto que no rigió.
 */
export function BudgetNotFound() {
  return (
    <DataState
      icon={FileX}
      title="Presupuesto no encontrado"
      description="Este plan no tiene un presupuesto presentado para imprimir."
    />
  );
}
