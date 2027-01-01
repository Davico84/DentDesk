import { NavLink, Outlet } from "react-router-dom";
import { LogOut } from "lucide-react";
import { ThemeToggle } from "@/modules/core/ui/theme-toggle";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { usePlatformLogout } from "@/modules/platform/hooks/usePlatformLogout";
import { ConsoleBar } from "@/modules/platform/components/ConsoleBar";
import { cn } from "@/modules/core/utils/cn";
import { PATHS } from "@/routes/paths";

const NAV = [
  { to: PATHS.PLATFORM_CLINICS, label: "Clínicas" },
  { to: PATHS.PLATFORM_PLANS, label: "Precios" },
] as const;

const barAction =
  "inline-flex min-h-11 items-center gap-2 rounded-md px-2 text-sm sm:px-3 font-medium transition-colors " +
  "focus-visible:outline-hidden focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 " +
  "focus-visible:ring-offset-console";

/**
 * Marco de la consola (add-platform-console D5): la franja oscura con la navegación de la plataforma, el correo de la
 * cuenta y cerrar sesión, y el único `<main>`. Sin la barra lateral, el branding ni los avisos de la clínica: es el
 * backoffice que gestiona *otras* organizaciones, el caso que `docs/frontend.md` §1 reserva para un layout propio.
 */
export function PlatformLayout() {
  const email = usePlatformSessionStore.use.email();
  const logout = usePlatformLogout();

  return (
    <div className="flex min-h-screen flex-col bg-muted/40">
      <ConsoleBar>
        <nav aria-label="Consola de plataforma" className="flex items-center gap-1">
          {NAV.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) =>
                cn(
                  barAction,
                  isActive
                    ? "bg-console-foreground/10 text-console-foreground"
                    : "text-console-foreground/70 hover:text-console-foreground",
                )
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="ml-auto flex items-center gap-1 sm:gap-2">
          <span className="hidden text-sm text-console-foreground/70 md:inline">{email}</span>
          <ThemeToggle className="size-11 border-console-foreground/20 bg-console-foreground/10 text-console-foreground hover:bg-console-foreground/20 hover:text-console-foreground" />
          <button
            type="button"
            onClick={() => logout.mutate()}
            disabled={logout.isPending}
            className={cn(barAction, "text-console-foreground/80 hover:text-console-foreground disabled:opacity-60")}
          >
            <LogOut aria-hidden className="size-4" />
            <span className="max-sm:sr-only">{logout.isPending ? "Cerrando sesión…" : "Cerrar sesión"}</span>
          </button>
        </div>
      </ConsoleBar>
      <main className="flex-1 bg-background">
        <Outlet />
      </main>
    </div>
  );
}
