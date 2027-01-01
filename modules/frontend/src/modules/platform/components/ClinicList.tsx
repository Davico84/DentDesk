import { useState } from "react";
import { Plus, Search } from "lucide-react";
import { PageContainer } from "@/modules/core/components/PageContainer";
import { Button } from "@/modules/core/ui/button";
import { Input } from "@/modules/core/ui/input";
import { useClinics } from "../hooks/usePlatformApi";
import { filterClinics } from "../utils/platformDisplay";
import { ClinicListSkeleton } from "./ClinicListSkeleton";
import { ClinicRow } from "./ClinicRow";
import { ClinicSearchEmpty } from "./ClinicSearchEmpty";
import { ClinicsEmpty } from "./ClinicsEmpty";
import { CreateClinicDialog } from "./CreateClinicDialog";
import { PlatformLoadError } from "./PlatformLoadError";

/**
 * Lista de clínicas de la consola: de la que vence antes a la que vence después (orden del servidor), con buscador por
 * nombre o `slug` y el alta de una clínica nueva.
 */
export function ClinicList() {
  const clinics = useClinics();
  const [query, setQuery] = useState("");
  const [creating, setCreating] = useState(false);
  const all = clinics.data ?? [];
  const visible = filterClinics(all, query);

  return (
    <PageContainer>
      <div className="flex flex-wrap items-end gap-4">
        <div className="min-w-0 flex-1">
          <h1 className="text-2xl font-bold tracking-tight">Clínicas</h1>
          <p className="text-sm text-muted-foreground">Primero la que vence antes.</p>
        </div>
        <Button onClick={() => setCreating(true)}>
          <Plus aria-hidden className="size-4" />
          Nueva clínica
        </Button>
      </div>
      <div className="relative max-w-sm">
        <Search className="pointer-events-none absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
        <Input
          type="search"
          className="h-11 rounded-xl pl-10"
          placeholder="Buscar por nombre o slug…"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          aria-label="Buscar clínica"
        />
      </div>
      <div className="overflow-hidden rounded-2xl border bg-card shadow-xs">
        <div
          aria-hidden="true"
          className="hidden grid-cols-[minmax(0,1fr)_8rem_9rem_10rem_1rem] gap-x-4 border-b bg-muted/50 px-4 py-2.5 text-xs font-medium text-muted-foreground sm:grid"
        >
          <span>Clínica</span>
          <span>Estado</span>
          <span>Cubierta hasta</span>
          <span>Días</span>
        </div>
        {clinics.isLoading ? (
          <ClinicListSkeleton />
        ) : clinics.isError ? (
          <PlatformLoadError what="las clínicas" onRetry={() => void clinics.refetch()} />
        ) : all.length === 0 ? (
          <ClinicsEmpty />
        ) : visible.length === 0 ? (
          <ClinicSearchEmpty onClear={() => setQuery("")} />
        ) : (
          <ul className="divide-y" aria-label="Clínicas">
            {visible.map((clinic) => (
              <ClinicRow key={clinic.organizationId} clinic={clinic} />
            ))}
          </ul>
        )}
      </div>
      <CreateClinicDialog open={creating} onOpenChange={setCreating} />
    </PageContainer>
  );
}
