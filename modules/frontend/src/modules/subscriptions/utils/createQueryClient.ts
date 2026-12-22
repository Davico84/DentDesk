import { MutationCache, QueryClient, type DefaultOptions } from "@tanstack/react-query";
import { getApiProblem } from "@/modules/core/utils/apiError";
import { SUBSCRIPTION_KEYS } from "../hooks/useSubscriptionApi";

/** El `type` del rechazo de una escritura porque la clínica está en solo lectura (ADR-0024). */
const SUBSCRIPTION_READ_ONLY = "/errors/subscription-read-only";

/**
 * El `QueryClient` de la aplicación. Cuando una escritura se rechaza por solo lectura, vuelve a pedir la suscripción y el
 * aviso aparece sin recargar. Va en la caché de **mutaciones** porque solo las escrituras reciben ese error, y corre
 * aunque la mutación tenga su propio `onError` (add-subscriptions D9).
 */
export function createQueryClient(defaultOptions?: DefaultOptions): QueryClient {
  const queryClient: QueryClient = new QueryClient({
    defaultOptions,
    mutationCache: new MutationCache({
      onError: (error) => {
        if (getApiProblem(error)?.type === SUBSCRIPTION_READ_ONLY) {
          void queryClient.invalidateQueries({ queryKey: SUBSCRIPTION_KEYS.all });
        }
      },
    }),
  });
  return queryClient;
}
