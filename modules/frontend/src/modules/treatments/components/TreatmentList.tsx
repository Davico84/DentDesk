import { useState } from "react";
import { Plus, Stethoscope } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { HintTooltip } from "@/modules/core/components/HintTooltip";
import { Button } from "@/modules/core/ui/button";
import type { TreatmentResponse } from "@/modules/core/services/generated/model";
import { getApiProblem } from "@/modules/core/utils/apiError";
import { useMyClinicalCapacity } from "@/modules/staff/hooks/useProfessionalCredential";
import { useSessionStore } from "@/store/useSessionStore";
import { useProcedures, usePatientTreatments } from "../hooks/useTreatmentsApi";
import { formatPen } from "@/modules/core/utils/money";
import { AnnulTreatmentDialog } from "./AnnulTreatmentDialog";
import { RegisterTreatmentDialog } from "./RegisterTreatmentDialog";
import { TreatmentRow } from "./TreatmentRow";
import { TreatmentsAccessDenied } from "./TreatmentsAccessDenied";
import { TreatmentsListError } from "./TreatmentsListError";
import { TreatmentsListSkeleton } from "./TreatmentsListSkeleton";

const CAPACITY_REQUIRED = "/errors/clinical-capacity-required";

/**
 * Tratamientos realizados de un paciente (o de una nota, con `consultationNoteId`), con su total y las acciones de
 * registrar y anular. Dato clínico: sin capacidad clínica no se pide la lista y se muestra el acceso denegado con el
 * motivo; si el servidor igual responde `403`, manda el servidor.
 */
export function TreatmentList({ patientId, consultationNoteId }: { patientId: number; consultationNoteId?: number }) {
  const { capacity, isLoading: capacityLoading } = useMyClinicalCapacity();
  const knownWithout = capacity !== undefined && capacity.state !== "ENABLED";
  const treatments = usePatientTreatments(patientId, consultationNoteId, { enabled: !capacityLoading && !knownWithout });
  const activeProcedures = useProcedures("", true);
  const userId = useSessionStore((s) => s.user?.id);
  const [registering, setRegistering] = useState(false);
  const [annulling, setAnnulling] = useState<TreatmentResponse | null>(null);

  const problem = getApiProblem(treatments.error) as { type?: string; reason?: string } | undefined;
  if (knownWithout || problem?.type === CAPACITY_REQUIRED) {
    return <TreatmentsAccessDenied reason={knownWithout ? capacity?.state : problem?.reason} />;
  }

  const data = treatments.data;
  const noProcedures = activeProcedures.data !== undefined && activeProcedures.data.length === 0;
  const blockedReason = !data?.enabledForTreatment
    ? "Primero debe sellarse la Historia Clínica del paciente."
    : noProcedures
      ? "El tarifario no tiene procedimientos activos: pide al administrador que los agregue en Ajustes → Tarifario."
      : "";

  return (
    <section className="flex flex-col gap-4" aria-label="Tratamientos">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-sm text-muted-foreground">
          {data ? (
            <>
              Total registrado: <span className="font-mono font-semibold text-foreground">{formatPen(data.totalRegistered)}</span>
            </>
          ) : null}
        </p>
        {blockedReason && data ? (
          <HintTooltip content={blockedReason} triggerDisabled>
            <Button disabled>
              <Plus className="mr-2 size-4" aria-hidden="true" />
              Registrar tratamiento
            </Button>
          </HintTooltip>
        ) : (
          <Button onClick={() => setRegistering(true)} disabled={!data}>
            <Plus className="mr-2 size-4" aria-hidden="true" />
            Registrar tratamiento
          </Button>
        )}
      </div>
      {blockedReason && data ? (
        <p role="status" className="text-sm text-muted-foreground">
          {blockedReason}
        </p>
      ) : null}

      <div className="overflow-hidden rounded-2xl border bg-card shadow-xs">
        {treatments.isLoading || capacityLoading ? (
          <TreatmentsListSkeleton />
        ) : treatments.isError ? (
          <TreatmentsListError what="los tratamientos" />
        ) : !data || data.items.length === 0 ? (
          <DataState
            icon={Stethoscope}
            title="Sin tratamientos registrados"
            description={consultationNoteId ? "En esta atención todavía no se registró ninguno." : "Aún no se registró ninguno."}
          />
        ) : (
          <ul className="divide-y" aria-label="Tratamientos realizados">
            {data.items.map((treatment) => (
              <TreatmentRow
                key={treatment.id}
                treatment={treatment}
                canAnnul={treatment.signedByUserId === userId}
                onAnnul={() => setAnnulling(treatment)}
              />
            ))}
          </ul>
        )}
      </div>

      <RegisterTreatmentDialog
        patientId={patientId}
        consultationNoteId={consultationNoteId}
        open={registering}
        onOpenChange={setRegistering}
      />
      <AnnulTreatmentDialog patientId={patientId} treatment={annulling} onClose={() => setAnnulling(null)} />
    </section>
  );
}
