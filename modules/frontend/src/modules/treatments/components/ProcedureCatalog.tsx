import { useState } from "react";
import { Plus, ReceiptText, Search } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { PageContainer } from "@/modules/core/components/PageContainer";
import { useDebouncedValue } from "@/modules/core/hooks/useDebouncedValue";
import { Button } from "@/modules/core/ui/button";
import { ConfirmDialog } from "@/modules/core/ui/confirm-dialog";
import { Input } from "@/modules/core/ui/input";
import type { ProcedureResponse } from "@/modules/core/services/generated/model";
import { useProcedures, useSetProcedureActive } from "../hooks/useTreatmentsApi";
import { ProcedureFormDialog } from "./ProcedureFormDialog";
import { ProcedureRow } from "./ProcedureRow";
import { TreatmentsListError } from "./TreatmentsListError";
import { TreatmentsListSkeleton } from "./TreatmentsListSkeleton";

/**
 * Tarifario de la clínica (solo ADMIN, add-treatments): búsqueda por nombre o código, agregar, editar y desactivar o
 * reactivar. Un procedimiento no se borra; los tratamientos ya registrados conservan el nombre y el precio con que se
 * registraron.
 */
export function ProcedureCatalog() {
  const [query, setQuery] = useState("");
  const debounced = useDebouncedValue(query.trim());
  const procedures = useProcedures(debounced);
  const setActive = useSetProcedureActive();
  const [editing, setEditing] = useState<ProcedureResponse | null>(null);
  const [formOpen, setFormOpen] = useState(false);
  const [deactivating, setDeactivating] = useState<ProcedureResponse | null>(null);

  // Desactivar se confirma (deja de ofrecerse al registrar); reactivar no quita nada y va directo.
  const toggleActive = (procedure: ProcedureResponse) => {
    if (procedure.active) setDeactivating(procedure);
    else setActive.mutate({ id: procedure.id, active: true });
  };

  const confirmDeactivate = () => {
    if (!deactivating) return;
    setActive.mutate({ id: deactivating.id, active: false }, { onSettled: () => setDeactivating(null) });
  };

  const openForm = (procedure: ProcedureResponse | null) => {
    setEditing(procedure);
    setFormOpen(true);
  };

  const list = procedures.data ?? [];

  return (
    <PageContainer>
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Tarifario</h1>
          <p className="mt-1 text-sm text-muted-foreground">
            Los procedimientos de tu clínica y su precio. Se ofrecen al registrar un tratamiento.
          </p>
        </div>
        <Button onClick={() => openForm(null)}>
          <Plus className="mr-2 size-4" aria-hidden="true" />
          Agregar procedimiento
        </Button>
      </header>

      <div className="relative mt-6">
        <Search className="pointer-events-none absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input
          type="search"
          className="h-11 rounded-xl pl-10"
          placeholder="Buscar por nombre o código…"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          aria-label="Buscar en el tarifario"
        />
      </div>

      <div className="mt-4 overflow-hidden rounded-2xl border bg-card shadow-xs">
        {procedures.isLoading ? (
          <TreatmentsListSkeleton />
        ) : procedures.isError ? (
          <TreatmentsListError what="el tarifario" />
        ) : list.length === 0 ? (
          <DataState
            icon={ReceiptText}
            title={debounced ? "Ningún procedimiento coincide" : "Todavía no hay procedimientos"}
            description={
              debounced ? "Prueba con otro nombre o código." : "Agrega los procedimientos que realiza tu clínica."
            }
          />
        ) : (
          <ul className="divide-y" aria-label="Procedimientos del tarifario">
            {list.map((procedure) => (
              <ProcedureRow
                key={procedure.id}
                procedure={procedure}
                onEdit={() => openForm(procedure)}
                onToggleActive={() => toggleActive(procedure)}
              />
            ))}
          </ul>
        )}
      </div>

      <ProcedureFormDialog procedure={editing} open={formOpen} onOpenChange={setFormOpen} />
      <ConfirmDialog
        open={deactivating !== null}
        onOpenChange={(open) => (open ? null : setDeactivating(null))}
        title={`¿Desactivar ${deactivating?.name ?? ""}?`}
        description="Dejará de ofrecerse al registrar tratamientos. Los tratamientos ya registrados no cambian y puedes reactivarlo cuando quieras."
        confirmLabel="Desactivar"
        onConfirm={confirmDeactivate}
        pending={setActive.isPending}
      />
    </PageContainer>
  );
}
