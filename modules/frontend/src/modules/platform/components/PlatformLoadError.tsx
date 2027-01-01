import { AlertCircle } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { Button } from "@/modules/core/ui/button";

/** Algo de la consola no pudo cargarse. Dice qué hacer y ofrece reintentar. */
export function PlatformLoadError({ what, onRetry }: { what: string; onRetry: () => void }) {
  return (
    <DataState
      icon={AlertCircle}
      variant="destructive"
      title={`No pudimos cargar ${what}`}
      description="Revisa tu conexión e inténtalo de nuevo."
      action={<Button variant="outline" onClick={onRetry}>Reintentar</Button>}
    />
  );
}
