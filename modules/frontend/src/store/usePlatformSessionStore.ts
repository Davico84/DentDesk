import { create } from "zustand";
import type { PlatformAuthResponse } from "@/modules/core/services/generated/model";
import { createSelectors } from "./createSelectors";
import type { SessionStatus } from "./useSessionStore";

/**
 * Sesión de plataforma (add-platform-console design.md D4), **separada** de la de la clínica: cada una tiene su
 * token, su refresco y su cookie, y limpiar una nunca toca la otra. El access token vive solo en memoria; tras
 * recargar se restaura con `/platform/auth/refresh` (cookie HttpOnly `platform_refresh_token`).
 *
 * `expired` distingue una sesión que terminó sola (las 8 h, o la cuenta dada de baja) de un logout: el login de la
 * consola lo usa para avisar que la sesión venció.
 */
interface PlatformSessionState {
  accessToken: string | null;
  email: string | null;
  sessionExpiresAt: string | null;
  status: SessionStatus;
  expired: boolean;
  setSession: (session: PlatformAuthResponse) => void;
  setStatus: (status: SessionStatus) => void;
  /** Cierre pedido (logout) o sin sesión que restaurar. */
  clear: () => void;
  /** La sesión terminó sin que se pidiera: la consola avisa en el login. */
  expire: () => void;
}

const signedOut = { accessToken: null, email: null, sessionExpiresAt: null, status: "unauthenticated" as const };

const usePlatformSessionStoreBase = create<PlatformSessionState>((set) => ({
  accessToken: null,
  email: null,
  sessionExpiresAt: null,
  status: "idle",
  expired: false,
  setSession: ({ accessToken, email, sessionExpiresAt }) =>
    set({ accessToken, email, sessionExpiresAt, status: "authenticated", expired: false }),
  setStatus: (status) => set({ status }),
  clear: () => set({ ...signedOut, expired: false }),
  expire: () => set({ ...signedOut, expired: true }),
}));

export const usePlatformSessionStore = createSelectors(usePlatformSessionStoreBase);
