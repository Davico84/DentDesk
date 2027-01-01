import type { ReactNode } from "react";
import { Logo } from "@/modules/core/ui/logo";

/**
 * Franja superior de la consola, en tinta oscura en los dos temas (`bg-console`): dice de un vistazo que se está en la
 * plataforma y no dentro de una clínica (dirección visual aprobada, add-platform-console tarea 2.4).
 */
export function ConsoleBar({ children }: { children?: ReactNode }) {
  return (
    <header className="bg-console text-console-foreground">
      <div className="mx-auto flex min-h-14 w-full max-w-5xl flex-wrap items-center gap-x-3 gap-y-2 px-4 py-2 sm:gap-x-6 sm:px-6">
        <div className="flex items-center gap-2">
          <Logo variant="dark" className="h-6 w-auto" />
          <span className="text-sm font-medium text-console-foreground/70 max-sm:sr-only">Plataforma</span>
        </div>
        {children}
      </div>
    </header>
  );
}
