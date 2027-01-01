/**
 * A qué sesión pertenece una petición (add-platform-console design.md D4). Se decide por el **pathname** de la
 * API, no buscando texto en la URL entera: `/platform/...` es de la plataforma y todo lo demás de la clínica.
 */
export type SessionScope = "clinic" | "platform";

/** Rutas de sesión que no se reintentan tras un `401`: un rechazo ahí no se arregla renovando. */
const SESSION_PATHS = new Set([
  "/auth/login",
  "/auth/register",
  "/auth/refresh",
  "/auth/logout",
  "/platform/auth/login",
  "/platform/auth/refresh",
  "/platform/auth/logout",
]);

const ORIGIN = "http://api.invalid";

/**
 * Pathname de la petición relativo a la base de la API: `"/api/platform/x?y"` con base `"/api"` → `"/platform/x"`.
 * Acepta URLs relativas (las del cliente orval) y absolutas.
 */
export function apiPathname(url: string | undefined, baseUrl: string | undefined): string {
  if (!url) return "";
  const basePath = new URL(baseUrl ?? "", ORIGIN).pathname.replace(/\/+$/, "");
  let path = new URL(url, ORIGIN).pathname;
  if (basePath && (path === basePath || path.startsWith(`${basePath}/`))) {
    path = path.slice(basePath.length) || "/";
  }
  return path;
}

export function sessionScope(pathname: string): SessionScope {
  return pathname === "/platform" || pathname.startsWith("/platform/") ? "platform" : "clinic";
}

export function isSessionPath(pathname: string): boolean {
  return SESSION_PATHS.has(pathname);
}
