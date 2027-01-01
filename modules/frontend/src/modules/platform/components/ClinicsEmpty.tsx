import { Building2 } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";

/** Todavía no hay clínicas: la primera se da de alta con "Nueva clínica". */
export function ClinicsEmpty() {
  return (
    <DataState
      icon={Building2}
      title="Todavía no hay clínicas"
      description="Da de alta la primera con Nueva clínica: le llegará la invitación a su administrador."
    />
  );
}
