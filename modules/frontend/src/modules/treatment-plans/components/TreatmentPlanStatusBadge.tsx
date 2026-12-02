import { StatusBadge } from "@/modules/core/components/StatusBadge";
import type { TreatmentPlanResponseStatus } from "@/modules/core/services/generated/model";
import { PLAN_STATUS } from "../utils/planDisplay";

/** Estado del plan sobre la píldora genérica de `core`. */
export function TreatmentPlanStatusBadge({ status }: { status: TreatmentPlanResponseStatus }) {
  return <StatusBadge tone={PLAN_STATUS[status].tone} label={PLAN_STATUS[status].label} />;
}
