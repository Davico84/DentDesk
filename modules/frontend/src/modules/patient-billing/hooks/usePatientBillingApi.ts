import { useMutation, useQuery, useQueryClient, type QueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import {
  annulPayment,
  getCashRegister,
  getPatientAccount,
  registerPayment,
} from "@/modules/core/services/generated/patient-billing";
import type { RegisterPaymentRequest } from "@/modules/core/services/generated/model";
import { getApiProblem } from "@/modules/core/utils/apiError";
import { TREATMENT_KEYS } from "@/modules/treatments/hooks/useTreatmentsApi";

/**
 * La cuenta cuelga de la raíz de tratamientos (add-patient-billing D8): registrar o anular un tratamiento cambia los
 * cargos, y así la cuenta se refresca sin que `treatments` conozca este módulo.
 */
export const BILLING_KEYS = {
  account: (patientId: number) => [...TREATMENT_KEYS.all, "account", patientId] as const,
  cashRegister: ["cash-register"] as const,
  cashRegisterOn: (date: string) => [...BILLING_KEYS.cashRegister, date] as const,
};

/** Cargos, pagos y saldo de un paciente. Dato administrativo: lo lee cualquier miembro. */
export function usePatientAccount(patientId: number) {
  return useQuery({
    queryKey: BILLING_KEYS.account(patientId),
    queryFn: () => getPatientAccount(patientId),
    retry: false,
  });
}

/** Caja de un día (solo ADMIN). Sin fecha válida no se pide. */
export function useCashRegister(date: string | null) {
  return useQuery({
    queryKey: BILLING_KEYS.cashRegisterOn(date ?? ""),
    queryFn: () => getCashRegister({ date: date ?? "" }),
    enabled: date !== null,
    retry: false,
  });
}

function refreshMoney(queryClient: QueryClient, patientId: number) {
  void queryClient.invalidateQueries({ queryKey: BILLING_KEYS.account(patientId) });
  void queryClient.invalidateQueries({ queryKey: BILLING_KEYS.cashRegister });
}

/**
 * Registrar un pago. La cuenta también se refresca si falla sin ser un error de los datos: la respuesta pudo perderse
 * con el pago ya registrado, o el identificador ya estaba usado (D3), y quien cobra tiene que ver si figura.
 */
export function useRegisterPayment(patientId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (data: RegisterPaymentRequest) => registerPayment(patientId, data),
    onSuccess: () => {
      refreshMoney(queryClient, patientId);
      toast.success("Pago registrado");
    },
    onError: (error) => {
      if (getApiProblem(error)?.status !== 400) refreshMoney(queryClient, patientId);
    },
  });
}

/** Anular un pago con motivo. Si el servidor lo rechaza (ya anulado, cambió el día), la cuenta muestra lo que quedó. */
export function useAnnulPayment(patientId: number) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: number; reason: string }) => annulPayment(patientId, id, { reason }),
    onSuccess: () => {
      refreshMoney(queryClient, patientId);
      toast.success("Pago anulado");
    },
    onError: (error) => {
      if (getApiProblem(error)?.status !== 400) refreshMoney(queryClient, patientId);
    },
  });
}
