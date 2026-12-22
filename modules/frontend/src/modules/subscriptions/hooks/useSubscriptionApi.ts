import { useQuery } from "@tanstack/react-query";
import {
  getSubscriptionAccess,
  getSubscriptionDetail,
} from "@/modules/core/services/generated/subscriptions";

export const SUBSCRIPTION_KEYS = {
  all: ["subscription"] as const,
  access: () => [...SUBSCRIPTION_KEYS.all, "access"] as const,
  detail: () => [...SUBSCRIPTION_KEYS.all, "detail"] as const,
};

/** Si la clínica está en solo lectura y qué módulos tiene. Lo lee cualquier miembro; no trae fechas ni montos. */
export function useSubscriptionAccess() {
  return useQuery({
    queryKey: SUBSCRIPTION_KEYS.access(),
    queryFn: () => getSubscriptionAccess(),
    retry: false,
  });
}

/** Estado, fechas, plan y periodos. Solo `ADMIN`: para otro rol no se pide (el servidor responde `403`). */
export function useSubscriptionDetail({ enabled = true }: { enabled?: boolean } = {}) {
  return useQuery({
    queryKey: SUBSCRIPTION_KEYS.detail(),
    queryFn: () => getSubscriptionDetail(),
    enabled,
    retry: false,
  });
}
