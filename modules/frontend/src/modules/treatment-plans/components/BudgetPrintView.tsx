import { getApiProblem } from "@/modules/core/utils/apiError";
import { usePatient } from "@/modules/patients/hooks/usePatientsApi";
import { useMyClinicalCapacity } from "@/modules/staff/hooks/useProfessionalCredential";
import { TreatmentsListError } from "@/modules/treatments/components/TreatmentsListError";
import { TreatmentsListSkeleton } from "@/modules/treatments/components/TreatmentsListSkeleton";
import { treatmentPlanPath } from "@/routes/paths";
import { useBrandingStore } from "@/store/useBrandingStore";
import { useSessionStore } from "@/store/useSessionStore";
import { usePatientPlans } from "../hooks/useTreatmentPlansApi";
import { canPrintBudget } from "../utils/planDisplay";
import { BudgetDocument } from "./BudgetDocument";
import { BudgetNotFound } from "./BudgetNotFound";
import { BudgetToolbar } from "./BudgetToolbar";
import { PlanAccessDenied } from "./PlanAccessDenied";

const CAPACITY_REQUIRED = "/errors/clinical-capacity-required";

/**
 * Vista del presupuesto para imprimir (update-treatment-plans-printable-budget D1, D2): fuera del shell, el documento y
 * una barra que no se imprime. Lee el paciente y los planes con las mismas claves de caché que la pantalla del plan, y
 * busca el plan por id. Sin capacidad clínica no pide los planes: acceso denegado con el motivo, como el plan.
 */
export function BudgetPrintView({ patientId, planId }: { patientId: number; planId: number }) {
  const { capacity, isLoading: capacityLoading } = useMyClinicalCapacity();
  const knownWithout = capacity !== undefined && capacity.state !== "ENABLED";
  const plans = usePatientPlans(patientId, { enabled: !capacityLoading && !knownWithout });
  const patient = usePatient(patientId);
  const organizationName = useSessionStore.use.user()?.organizationName ?? "";
  const logoUrl = useBrandingStore.use.logoUrl();

  const problem = getApiProblem(plans.error) as { type?: string; reason?: string } | undefined;
  const denied = knownWithout || problem?.type === CAPACITY_REQUIRED;
  const plan = plans.data ? [plans.data.current, ...plans.data.history].find((p) => p?.id === planId) : undefined;
  const printable = !denied && plan && patient.data && canPrintBudget(plan.status) && plan.blocks.length > 0;
  // Un paciente que no existe (o de otra clínica) responde 404, tanto al pedir el paciente como sus planes: es un
  // presupuesto que no se encuentra, no un fallo de red.
  const notFound = [plans.error, patient.error].some((error) => getApiProblem(error)?.status === 404);

  let body;
  if (denied) {
    body = <PlanAccessDenied reason={knownWithout ? capacity?.state : problem?.reason} />;
  } else if (capacityLoading || plans.isLoading || patient.isLoading) {
    body = (
      <div className="mx-auto w-full max-w-[210mm] overflow-hidden rounded-2xl border bg-card">
        <TreatmentsListSkeleton />
      </div>
    );
  } else if (notFound) {
    body = <BudgetNotFound />;
  } else if (plans.isError || patient.isError) {
    body = <TreatmentsListError what="el presupuesto" />;
  } else if (printable && plan && patient.data) {
    body = (
      <BudgetDocument organizationName={organizationName} logoUrl={logoUrl} patient={patient.data} plan={plan} />
    );
  } else {
    body = <BudgetNotFound />;
  }

  return (
    <div className="min-h-screen bg-muted px-4 py-8 print:min-h-0 print:bg-white print:p-0">
      <BudgetToolbar backTo={treatmentPlanPath(patientId)} canPrint={Boolean(printable)} />
      {body}
    </div>
  );
}
