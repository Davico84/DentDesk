import { render } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { http, HttpResponse, type RequestHandler } from "msw";
import { server } from "@/test/mocks/server";
import { PlatformRootLayout } from "@/layouts/PlatformRootLayout";
import { platformRoutes } from "@/routes/platformRoutes";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { PLATFORM_SESSION } from "./platformFixtures";

/**
 * Monta la consola real (rutas, guardas y layouts) en `path`. Por defecto con sesión de plataforma vigente: el
 * refresco del arranque la restaura. `loggedIn: false` la deja sin sesión.
 */
export function renderConsole(
  path: string,
  { handlers = [], loggedIn = true }: { handlers?: RequestHandler[]; loggedIn?: boolean } = {},
) {
  usePlatformSessionStore.setState({
    accessToken: null,
    email: null,
    sessionExpiresAt: null,
    status: "idle",
    expired: false,
  });
  server.use(
    http.post("*/platform/auth/refresh", () =>
      loggedIn ? HttpResponse.json(PLATFORM_SESSION) : new HttpResponse(null, { status: 401 }),
    ),
    ...handlers,
  );
  const router = createMemoryRouter([{ element: <PlatformRootLayout />, children: platformRoutes }], {
    initialEntries: [path],
  });
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return {
    router,
    ...render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    ),
  };
}
