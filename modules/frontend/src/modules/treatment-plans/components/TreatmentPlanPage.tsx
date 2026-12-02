import { ClipboardList, Plus } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { HintTooltip } from "@/modules/core/components/HintTooltip";
import { Button } from "@/modules/core/ui/button";
import { getApiProblem } from "@/modules/core/utils/apiError";
import { useMyClinicalCapacity } from "@/modules/staff/hooks/useProfessionalCredential";
import { TreatmentsListError } from "@/modules/treatments/components/TreatmentsListError";
import { TreatmentsListSkeleton } from "@/modules/treatments/components/TreatmentsListSkeleton";
import { useCreatePlan, usePatientPlans } from "../hooks/useTreatmentPlansApi";
import { PlanAccessDenied } from "./PlanAccessDenied";
import { TreatmentPlanCard } from "./TreatmentPlanCard";

const CAPACITY_REQUIRED = "/errors/clinical-capacity-required";

/**
 * Plan de tratamiento del paciente (add-treatment-plans design.md D8): el plan vivo con su presupuesto y acciones, y
 * el historial de planes cerrados. Dato clínico: sin capacidad clínica no se piden los planes y se muestra el acceso
 * denegado con el motivo.
 */
export function TreatmentPlanPage({ patientId }: { patientId: number }) {
  const { capacity, isLoading: capacityLoading } = useMyClinicalCapacity();
  const knownWithout = capacity !== undefined && capacity.state !== "ENABLED";
  const plans = usePatientPlans(patientId, { enabled: !capacityLoading && !knownWithout });
  const create = useCreatePlan(patientId);

  const problem = getApiProblem(plans.error) as { type?: string; reason?: string } | undefined;
  if (knownWithout || problem?.type === CAPACITY_REQUIRED) {
    return <PlanAccessDenied reason={knownWithout ? capacity?.state : problem?.reason} />;
  }
  if (plans.isLoading || capacityLoading) {
    return (
      <div className="overflow-hidden rounded-2xl border bg-card">
        <TreatmentsListSkeleton />
      </div>
    );
  }
  if (plans.isError || !plans.data) {
    return <TreatmentsListError what="el plan de tratamiento" />;
  }

  const { current, history, enabledForTreatment } = plans.data;
  const createButton = (
    <Button onClick={() => create.mutate(undefined)} disabled={!enabledForTreatment || create.isPending}>
      <Plus className="mr-2 size-4" aria-hidden="true" />
      Crear plan de tratamiento
    </Button>
  );

  return (
    <div className="flex flex-col gap-6">
      {current ? (
        <TreatmentPlanCard patientId={patientId} plan={current} canCopy={false} />
      ) : (
        <DataState
          icon={ClipboardList}
          title="Sin plan de tratamiento en curso"
          description={
            enabledForTreatment
              ? "Crea el plan para armar el presupuesto del paciente."
              : "Primero debe sellarse la Historia Clínica del paciente."
          }
          action={
            enabledForTreatment ? (
              createButton
            ) : (
              <HintTooltip content="Primero debe sellarse la Historia Clínica del paciente." triggerDisabled>
                {createButton}
              </HintTooltip>
            )
          }
        />
      )}

      {history.length > 0 ? (
        <details className="group rounded-2xl border bg-card">
          <summary className="cursor-pointer select-none px-5 py-4 text-sm font-medium">
            Historial ({history.length})
          </summary>
          <div className="flex flex-col gap-4 border-t p-4">
            {history.map((plan) => (
              <TreatmentPlanCard key={plan.id} patientId={patientId} plan={plan} canCopy={!current} />
            ))}
          </div>
        </details>
      ) : null}
    </div>
  );
}
