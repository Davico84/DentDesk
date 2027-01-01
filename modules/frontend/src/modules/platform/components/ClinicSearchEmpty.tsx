import { SearchX } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { Button } from "@/modules/core/ui/button";

/** Ninguna clínica coincide con lo escrito. */
export function ClinicSearchEmpty({ onClear }: { onClear: () => void }) {
  return (
    <DataState
      icon={SearchX}
      variant="muted"
      title="Ninguna clínica coincide"
      description="Prueba con otra parte del nombre o del slug."
      action={<Button variant="outline" onClick={onClear}>Limpiar búsqueda</Button>}
    />
  );
}
