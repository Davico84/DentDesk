import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import {
  createProcedure,
  deactivateProcedure,
  listProcedures,
  reactivateProcedure,
  updateProcedure,
} from "@/modules/core/services/generated/procedures";
import { annulTreatment, listTreatments, registerTreatment } from "@/modules/core/services/generated/treatments";
import type { ProcedureRequest, RegisterTreatmentRequest } from "@/modules/core/services/generated/model";
import { getUserFriendlyError } from "@/modules/core/utils/apiError";
import { refreshCapacityIfDenied } from "@/modules/staff/hooks/useProfessionalCredential";

/** Claves del tarifario y de los tratamientos (`docs/frontend.md` §2.2). */
export const PROCEDURE_KEYS = {
  all: ["procedures"] as const,
  list: (q: string, activeOnly: boolean) => [...PROCEDURE_KEYS.all, "list", q, activeOnly] as const,
};

/**
 * Raíz `["treatments"]`: los planes (`treatment-plans`) cuelgan de ella, así registrar o anular un tratamiento refresca
 * también el avance del plan sin que este módulo dependa de `treatment-plans`.
 */
export const TREATMENT_KEYS = {
  all: ["treatments"] as const,
  patient: (patientId: number, noteId?: number) => [...TREATMENT_KEYS.all, patientId, noteId ?? null] as const,
};

/** Tarifario de la clínica; `q` busca en nombre o código. Dato administrativo: lo lee cualquier miembro. */
export function useProcedures(q = "", activeOnly = false) {
  return useQuery({
    queryKey: PROCEDURE_KEYS.list(q, activeOnly),
    queryFn: () => listProcedures({ q: q || undefined, activeOnly }),
  });
}

/** Escrituras del tarifario (solo ADMIN). El error de nombre o código repetido lo muestra el formulario. */
function useProcedureMutation<TArgs>(mutationFn: (args: TArgs) => Promise<unknown>, success: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: PROCEDURE_KEYS.all });
      toast.success(success);
    },
  });
}

export function useCreateProcedure() {
  return useProcedureMutation((data: ProcedureRequest) => createProcedure(data), "Procedimiento agregado");
}

export function useUpdateProcedure() {
  return useProcedureMutation(
    ({ id, data }: { id: number; data: ProcedureRequest }) => updateProcedure(id, data),
    "Procedimiento actualizado",
  );
}

export function useSetProcedureActive() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) =>
      active ? reactivateProcedure(id) : deactivateProcedure(id),
    onSuccess: (procedure) => {
      void queryClient.invalidateQueries({ queryKey: PROCEDURE_KEYS.all });
      toast.success(procedure.active ? "Procedimiento reactivado" : "Procedimiento desactivado");
    },
    onError: (error) => toast.error(getUserFriendlyError(error)),
  });
}

/**
 * Tratamientos del paciente (o solo los de una nota). Dato clínico: sin capacidad clínica el servidor responde
 * `403` y la pantalla lo muestra como acceso denegado, nunca como lista vacía. No se pide si `enabled` es falso.
 */
export function usePatientTreatments(patientId: number, noteId?: number, { enabled = true } = {}) {
  return useQuery({
    queryKey: TREATMENT_KEYS.patient(patientId, noteId),
    queryFn: () => listTreatments(patientId, { consultationNoteId: noteId }),
    enabled,
    retry: false,
  });
}

/** Mutaciones de tratamientos: invalidan todo lo del paciente; el error lo muestra el diálogo. */
function useTreatmentMutation<TArgs>(mutationFn: (args: TArgs) => Promise<unknown>, success: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: TREATMENT_KEYS.all });
      toast.success(success);
    },
    onError: (error) => refreshCapacityIfDenied(queryClient, error),
  });
}

export function useRegisterTreatment(patientId: number) {
  return useTreatmentMutation((data: RegisterTreatmentRequest) => registerTreatment(patientId, data), "Tratamiento registrado");
}

export function useAnnulTreatment(patientId: number) {
  return useTreatmentMutation(
    ({ id, reason }: { id: number; reason: string }) => annulTreatment(patientId, id, { reason }),
    "Tratamiento anulado",
  );
}
