import { useMyClinicalCapacity } from "@/modules/staff/hooks/useProfessionalCredential";
import { TreatmentList } from "./TreatmentList";

/**
 * "Tratamientos de esta atención" dentro de una nota de consulta: los enlazados a la nota y el registro con el enlace
 * precargado. Dato clínico: sin capacidad clínica la sección no aparece (la nota ya explica por qué no se firma).
 */
export function NoteTreatments({ patientId, noteId }: { patientId: number; noteId: number }) {
  const { capacity } = useMyClinicalCapacity();
  if (capacity?.state !== "ENABLED") return null;
  return (
    <div className="flex flex-col gap-3">
      <h3 className="text-sm font-semibold">Tratamientos de esta atención</h3>
      <TreatmentList patientId={patientId} consultationNoteId={noteId} />
    </div>
  );
}
