import { Navigate, Outlet, useLocation } from "react-router-dom";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { PATHS } from "@/routes/paths";

/**
 * Guarda de la consola (add-platform-console D5): exige la sesión de **plataforma**. Una sesión de clínica no
 * cuenta. Sin sesión lleva a `/platform/login`, con `expired=1` si la sesión terminó mientras se trabajaba.
 */
export function RequirePlatformAuth() {
  const status = usePlatformSessionStore.use.status();
  const expired = usePlatformSessionStore.use.expired();
  const location = useLocation();

  if (status !== "authenticated") {
    const to = expired ? `${PATHS.PLATFORM_LOGIN}?expired=1` : PATHS.PLATFORM_LOGIN;
    return <Navigate to={to} state={{ next: location.pathname }} replace />;
  }
  return <Outlet />;
}
