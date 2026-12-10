import { useParams } from "react-router-dom";
import { BudgetPrintView } from "@/modules/treatment-plans/components/BudgetPrintView";

/** Presupuesto del plan para imprimir: hoja de composición, fuera del shell; la lógica vive en `treatment-plans`. */
export function TreatmentPlanBudgetScreen() {
  const params = useParams();
  return <BudgetPrintView patientId={Number(params.id)} planId={Number(params.planId)} />;
}
