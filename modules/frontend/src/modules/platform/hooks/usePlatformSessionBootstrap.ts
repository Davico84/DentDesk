import { useEffect } from "react";
import { refreshPlatformSession } from "@/modules/core/config/httpClient";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import type { SessionStatus } from "@/store/useSessionStore";

/**
 * Restaura la sesión de plataforma al entrar a la consola con `/platform/auth/refresh` (la cookie
 * `platform_refresh_token` viaja sola). Single-flight compartido con el interceptor. Sin sesión que restaurar
 * queda sin autenticar, sin aviso de vencida: nadie estaba trabajando.
 */
export function usePlatformSessionBootstrap(): SessionStatus {
  const status = usePlatformSessionStore.use.status();
  const setStatus = usePlatformSessionStore.use.setStatus();
  const clear = usePlatformSessionStore.use.clear();

  useEffect(() => {
    if (usePlatformSessionStore.getState().status === "authenticated") return;
    setStatus("loading");
    refreshPlatformSession().catch(() => clear());
  }, [setStatus, clear]);

  return status;
}
