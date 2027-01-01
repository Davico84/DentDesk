import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type {
  AnnulSubscriptionPeriodRequest,
  GrantSubscriptionCourtesyRequest,
  LoginRequest,
  PlanListPriceRequest,
  PlatformOrganizationRequest,
  RegisterSubscriptionPaymentRequest,
} from "@/modules/core/services/generated/model";
import { platformLogin, provisionOrganization } from "@/modules/core/services/generated/platform";
import {
  annulSubscriptionPeriod,
  getOrganizationSubscription,
  grantSubscriptionCourtesy,
  listOrganizationSubscriptions,
  listSubscriptionPlans,
  registerSubscriptionPayment,
  setPlanListPrice,
} from "@/modules/core/services/generated/platform-subscriptions";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { PLATFORM_KEYS } from "./platformKeys";

/** Login de la consola: guarda la sesión de plataforma; la cookie de refresco la pone el servidor. */
export function usePlatformLogin() {
  const setSession = usePlatformSessionStore.use.setSession();
  return useMutation({
    mutationFn: (credentials: LoginRequest) => platformLogin(credentials),
    onSuccess: (session) => setSession(session),
  });
}

/** Todas las clínicas, de la que vence antes a la que vence después (el orden lo da el servidor). */
export function useClinics() {
  return useQuery({ queryKey: PLATFORM_KEYS.clinics(), queryFn: () => listOrganizationSubscriptions(), retry: false });
}

export function useClinicSubscription(organizationId: number) {
  return useQuery({
    queryKey: PLATFORM_KEYS.clinic(organizationId),
    queryFn: () => getOrganizationSubscription(organizationId),
    enabled: Number.isFinite(organizationId),
    retry: false,
  });
}

export function usePlans() {
  return useQuery({ queryKey: PLATFORM_KEYS.plans(), queryFn: () => listSubscriptionPlans(), retry: false });
}

/** Tras cambiar los periodos de una clínica, su detalle y la lista (estado y vencimiento) quedan viejos. */
function useRefreshClinic(organizationId: number) {
  const queryClient = useQueryClient();
  return () => {
    void queryClient.invalidateQueries({ queryKey: PLATFORM_KEYS.clinic(organizationId) });
    void queryClient.invalidateQueries({ queryKey: PLATFORM_KEYS.clinics(), exact: true });
  };
}

export function useRegisterPayment(organizationId: number) {
  const refresh = useRefreshClinic(organizationId);
  return useMutation({
    mutationFn: (request: RegisterSubscriptionPaymentRequest) => registerSubscriptionPayment(organizationId, request),
    onSuccess: refresh,
  });
}

export function useGrantCourtesy(organizationId: number) {
  const refresh = useRefreshClinic(organizationId);
  return useMutation({
    mutationFn: (request: GrantSubscriptionCourtesyRequest) => grantSubscriptionCourtesy(organizationId, request),
    onSuccess: refresh,
  });
}

/** Se refresca también al fallar: un `409` dice que hay otro periodo posterior que la pantalla todavía no ve. */
export function useAnnulPeriod(organizationId: number) {
  const refresh = useRefreshClinic(organizationId);
  return useMutation({
    mutationFn: ({ periodId, request }: { periodId: number; request: AnnulSubscriptionPeriodRequest }) =>
      annulSubscriptionPeriod(organizationId, periodId, request),
    onSettled: refresh,
  });
}

export function useSetListPrice() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ planCode, request }: { planCode: string; request: PlanListPriceRequest }) =>
      setPlanListPrice(planCode, request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: PLATFORM_KEYS.plans() }),
  });
}

export function useCreateClinic() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (request: PlatformOrganizationRequest) => provisionOrganization(request),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: PLATFORM_KEYS.clinics(), exact: true }),
  });
}
