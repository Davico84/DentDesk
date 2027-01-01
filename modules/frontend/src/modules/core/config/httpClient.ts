import axios, {
  type AxiosError,
  type AxiosRequestConfig,
  type InternalAxiosRequestConfig,
} from "axios";
import type { AuthResponse, PlatformAuthResponse } from "@/modules/core/services/generated/model";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { useSessionStore } from "@/store/useSessionStore";
import { useSlowRequestStore } from "@/store/useSlowRequestStore";
import { WARMING_AFTER_S } from "@/modules/core/utils/serverWarmup";
import { resolveApiBaseUrl } from "./apiBaseUrl";
import { apiPathname, isSessionPath, sessionScope, type SessionScope } from "./sessionRouting";

const BASE_URL = resolveApiBaseUrl(import.meta.env);

/** Instancia axios compartida. `withCredentials` para enviar la cookie de refresh. */
export const axiosInstance = axios.create({
  baseURL: BASE_URL,
  withCredentials: true,
});

function scopeOf(config: InternalAxiosRequestConfig | undefined): SessionScope {
  return sessionScope(apiPathname(config?.url, config?.baseURL ?? BASE_URL));
}

/**
 * Inyecta el access token (en memoria) de la sesión a la que pertenece la petición: `/platform/...` lleva el de la
 * plataforma y el resto el de la clínica (add-platform-console design.md D4). Nunca se manda el de una a la otra.
 */
axiosInstance.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token =
    scopeOf(config) === "platform"
      ? usePlatformSessionStore.getState().accessToken
      : useSessionStore.getState().accessToken;
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// --- Peticiones lentas (update-slow-request-notice D1) ---
// Cada petición arranca un timer; si vence antes de la respuesta, se marca lenta y la app muestra
// "Despertando el servidor…". La respuesta (éxito o error) cancela el timer y la quita. Un reintento
// tras un 401 es otra petición: tiene su propio id y su propio timer.

type TrackedConfig = InternalAxiosRequestConfig & { _slowId?: number; _slowTimer?: ReturnType<typeof setTimeout> };

let nextRequestId = 0;

axiosInstance.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const tracked = config as TrackedConfig;
  const id = ++nextRequestId;
  tracked._slowId = id;
  tracked._slowTimer = setTimeout(
    () => useSlowRequestStore.getState().markSlow(id, Date.now()),
    WARMING_AFTER_S * 1000,
  );
  return config;
});

function settle(config: InternalAxiosRequestConfig | undefined) {
  const tracked = config as TrackedConfig | undefined;
  if (tracked?._slowId === undefined) return;
  clearTimeout(tracked._slowTimer);
  useSlowRequestStore.getState().done(tracked._slowId);
}

axiosInstance.interceptors.response.use(
  (response) => {
    settle(response.config);
    return response;
  },
  (error: AxiosError) => {
    settle(error.config);
    return Promise.reject(error);
  },
);

// --- Refresco transparente ante 401 (single-flight) ---

type RetriableConfig = InternalAxiosRequestConfig & { _retry?: boolean };

let refreshPromise: Promise<string> | null = null;
let platformRefreshPromise: Promise<string> | null = null;

async function doRefresh(): Promise<string> {
  const { data } = await axiosInstance.post<AuthResponse>("/auth/refresh");
  useSessionStore.getState().setSession(data.accessToken, data.user);
  return data.accessToken;
}

/**
 * Refresca la sesión con **single-flight**: llamadas concurrentes (bootstrap al
 * recargar, StrictMode, varias peticiones con 401 a la vez) comparten una única
 * petición `/auth/refresh` en vuelo. Evita rotaciones concurrentes del refresh
 * token (que en el backend causaban un 500 por consumir la misma fila dos veces).
 */
export function refreshSession(): Promise<string> {
  refreshPromise ??= doRefresh().finally(() => {
    refreshPromise = null;
  });
  return refreshPromise;
}

async function doPlatformRefresh(): Promise<string> {
  const { data } = await axiosInstance.post<PlatformAuthResponse>("/platform/auth/refresh");
  usePlatformSessionStore.getState().setSession(data);
  return data.accessToken;
}

/** Como {@link refreshSession}, para la sesión de plataforma: su propio single-flight y su propia cookie. */
export function refreshPlatformSession(): Promise<string> {
  platformRefreshPromise ??= doPlatformRefresh().finally(() => {
    platformRefreshPromise = null;
  });
  return platformRefreshPromise;
}

axiosInstance.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetriableConfig | undefined;
    const status = error.response?.status;
    const pathname = apiPathname(original?.url, original?.baseURL ?? BASE_URL);

    if (status === 401 && original && !original._retry && !isSessionPath(pathname)) {
      original._retry = true;
      const platform = sessionScope(pathname) === "platform";
      try {
        const newToken = await (platform ? refreshPlatformSession() : refreshSession());
        original.headers.Authorization = `Bearer ${newToken}`;
        return axiosInstance(original);
      } catch (refreshError) {
        // Solo se limpia la sesión de la petición; la otra sigue. Las guardas redirigen a su login.
        if (platform) usePlatformSessionStore.getState().expire();
        else useSessionStore.getState().clear();
        return Promise.reject(refreshError);
      }
    }
    return Promise.reject(error);
  },
);

/** Mutator que consume el cliente generado por orval. */
export const customInstance = <T>(config: AxiosRequestConfig): Promise<T> =>
  axiosInstance({ ...config }).then(({ data }) => data as T);

export default customInstance;
