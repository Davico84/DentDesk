import { useLayoutEffect } from "react";
import { Outlet } from "react-router-dom";
import { MotionConfig } from "framer-motion";
import { Toaster } from "sonner";
import { ThemeManager } from "@/modules/core/theme/ThemeManager";
import { useElapsedWhile } from "@/modules/core/hooks/useElapsedWhile";
import { useOnlineStatus } from "@/modules/core/hooks/useOnlineStatus";
import { ServerWarmupScreen } from "@/modules/core/components/ServerWarmupScreen";
import { SlowRequestNotice } from "@/modules/core/components/SlowRequestNotice";
import { usePlatformSessionBootstrap } from "@/modules/platform/hooks/usePlatformSessionBootstrap";

/**
 * Raíz de la consola de plataforma (add-platform-console D5). Hermana de `RootLayout`, no hija: restaura la sesión
 * de **plataforma** (no la de la clínica) y usa los colores de Dentdesk, nunca la marca de una clínica abierta en el
 * mismo navegador. Al volver a la app de la clínica, su `useBranding` vuelve a pintar la marca.
 */
export function PlatformRootLayout() {
  const status = usePlatformSessionBootstrap();
  const waiting = status === "idle" || status === "loading";
  const elapsed = useElapsedWhile(waiting);
  const online = useOnlineStatus();

  // Antes de pintar: al llegar desde la app de la clínica sin recargar, su marca no alcanza a verse (Codex, ronda 1).
  useLayoutEffect(() => {
    ThemeManager.reset();
  }, []);

  if (waiting) {
    return <ServerWarmupScreen elapsedSeconds={elapsed} online={online} />;
  }
  return (
    <MotionConfig reducedMotion="user">
      <div className="min-h-screen bg-background text-foreground">
        <Outlet />
        <SlowRequestNotice />
        <Toaster richColors position="top-right" />
      </div>
    </MotionConfig>
  );
}
