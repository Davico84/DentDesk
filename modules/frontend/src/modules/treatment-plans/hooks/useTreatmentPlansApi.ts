import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import {
  abandonTreatmentPlan,
  acceptTreatmentPlan,
  addTreatmentPlanItem,
  annulTreatmentPlan,
  createTreatmentPlan,
  finalizeTreatmentPlan,
  listTreatmentPlans,
  presentTreatmentPlan,
  removeTreatmentPlanItem,
  updateTreatmentPlanItem,
} from "@/modules/core/services/generated/treatment-plans";
import type { TreatmentPlanItemRequest } from "@/modules/core/services/generated/model";
import { refreshCapacityIfDenied } from "@/modules/staff/hooks/useProfessionalCredential";
import { TREATMENT_KEYS } from "@/modules/treatments/hooks/useTreatmentsApi";

/**
 * Claves de los planes: cuelgan de la raíz de tratamientos, así registrar o anular un tratamiento (que cambia el avance
 * del plan) los refresca sin que `treatments` sepa de planes (`docs/frontend.md` §2.2).
 */
export const PLAN_KEYS = {
  all: [...TREATMENT_KEYS.all, "plans"] as const,
  patient: (patientId: number) => [...PLAN_KEYS.all, patientId] as const,
};

/** Plan vivo e historial del paciente. Dato clínico: sin capacidad, `403` → acceso denegado, no lista vacía. */
export function usePatientPlans(patientId: number, { enabled = true } = {}) {
  return useQuery({
    queryKey: PLAN_KEYS.patient(patientId),
    queryFn: () => listTreatmentPlans(patientId),
    enabled,
    retry: false,
  });
}

/** Mutaciones del plan: refrescan los planes; el error lo muestra quien llama (diálogo o aviso). */
function usePlanMutation<TArgs>(mutationFn: (args: TArgs) => Promise<unknown>, success: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: PLAN_KEYS.all });
      toast.success(success);
    },
    onError: (error) => refreshCapacityIfDenied(queryClient, error),
  });
}

export function useCreatePlan(patientId: number) {
  return usePlanMutation(
    (copyFromPlanId?: number) => createTreatmentPlan(patientId, { copyFromPlanId }),
    "Plan de tratamiento creado",
  );
}

export function useAddPlanItem(patientId: number, planId: number) {
  return usePlanMutation((data: TreatmentPlanItemRequest) => addTreatmentPlanItem(patientId, planId, data), "Ítem agregado");
}

export function useUpdatePlanItem(patientId: number, planId: number) {
  return usePlanMutation(
    ({ itemId, data }: { itemId: number; data: TreatmentPlanItemRequest }) =>
      updateTreatmentPlanItem(patientId, planId, itemId, data),
    "Ítem actualizado",
  );
}

export function useRemovePlanItem(patientId: number, planId: number) {
  return usePlanMutation((itemId: number) => removeTreatmentPlanItem(patientId, planId, itemId), "Ítem quitado");
}

export function usePresentPlan(patientId: number, planId: number) {
  return usePlanMutation(() => presentTreatmentPlan(patientId, planId), "Presupuesto presentado");
}

export function useAcceptPlan(patientId: number, planId: number) {
  return usePlanMutation(() => acceptTreatmentPlan(patientId, planId), "Aceptación registrada");
}

export function useAnnulPlan(patientId: number, planId: number) {
  return usePlanMutation((reason?: string) => annulTreatmentPlan(patientId, planId, { reason }), "Plan anulado");
}

export function useFinalizePlan(patientId: number, planId: number) {
  return usePlanMutation(() => finalizeTreatmentPlan(patientId, planId), "Plan finalizado");
}

export function useAbandonPlan(patientId: number, planId: number) {
  return usePlanMutation((reason: string) => abandonTreatmentPlan(patientId, planId, { reason }), "Plan abandonado");
}
