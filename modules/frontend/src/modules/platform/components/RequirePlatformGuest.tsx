import { Navigate, Outlet, useLocation } from "react-router-dom";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { PATHS } from "@/routes/paths";

/** El login de la consola, solo sin sesión de plataforma: con ella lleva a la lista o a donde iba. */
export function RequirePlatformGuest() {
  const status = usePlatformSessionStore.use.status();
  const location = useLocation();

  if (status === "authenticated") {
    const next = (location.state as { next?: string } | null)?.next;
    return <Navigate to={next ?? PATHS.PLATFORM_CLINICS} replace />;
  }
  return <Outlet />;
}
