import { useSearchParams } from "react-router-dom";
import { Clock } from "lucide-react";
import { ConsoleBar } from "./ConsoleBar";
import { PlatformLoginForm } from "./PlatformLoginForm";

/**
 * Login de la consola. Se llega solo por la URL: el login de la clínica no lo enlaza. Con `?expired=1` avisa que la
 * sesión de 8 horas terminó mientras se trabajaba.
 */
export function PlatformLogin() {
  const [params] = useSearchParams();
  const expired = params.get("expired") === "1";

  return (
    <div className="flex min-h-screen flex-col">
      <ConsoleBar />
      <main className="flex flex-1 justify-center px-4 py-12 sm:py-20">
        <div className="w-full max-w-sm">
          <h1 className="text-2xl font-bold tracking-tight">Entrar a la plataforma</h1>
          <p className="mt-1 text-sm text-muted-foreground">La sesión dura 8 horas.</p>
          {expired ? (
            <p role="status" className="mt-5 flex gap-2 rounded-lg bg-warning/10 px-3 py-2.5 text-sm text-foreground">
              <Clock aria-hidden className="mt-0.5 size-4 shrink-0 text-warning" />
              Tu sesión venció. Vuelve a entrar para seguir.
            </p>
          ) : null}
          <div className="mt-6">
            <PlatformLoginForm />
          </div>
        </div>
      </main>
    </div>
  );
}
