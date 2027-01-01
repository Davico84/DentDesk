import { useMutation, useQueryClient } from "@tanstack/react-query";
import { platformLogout } from "@/modules/core/services/generated/platform";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { PLATFORM_KEYS } from "./platformKeys";

/**
 * Cierra la sesión de plataforma: revoca su token y borra su cookie en el backend y limpia solo su store. La
 * sesión de clínica abierta en el mismo navegador sigue (add-platform-console, delta de authentication).
 */
export function usePlatformLogout() {
  const clear = usePlatformSessionStore.use.clear();
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: () => platformLogout(),
    onSettled: () => {
      clear();
      queryClient.removeQueries({ queryKey: PLATFORM_KEYS.all });
    },
  });
}
