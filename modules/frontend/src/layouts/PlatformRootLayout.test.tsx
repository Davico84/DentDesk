import { beforeEach, describe, expect, it } from "vitest";
import { act, render, screen } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { http, HttpResponse } from "msw";
import { server } from "@/test/mocks/server";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { useSessionStore } from "@/store/useSessionStore";
import { RequirePlatformAuth } from "@/modules/platform/components/RequirePlatformAuth";
import { RequirePlatformGuest } from "@/modules/platform/components/RequirePlatformGuest";
import { ThemeManager } from "@/modules/core/theme/ThemeManager";
import { PlatformRootLayout } from "./PlatformRootLayout";

const PLATFORM_SESSION = {
  accessToken: "plataforma",
  email: "root@dentdesk.test",
  sessionExpiresAt: "2027-01-04T23:00:00Z",
};

function renderConsoleAt(path: string) {
  const router = createMemoryRouter(
    [
      {
        path: "/platform",
        element: <PlatformRootLayout />,
        children: [
          { element: <RequirePlatformGuest />, children: [{ path: "login", element: <p>Login de la consola</p> }] },
          {
            element: <RequirePlatformAuth />,
            children: [{ path: "clinics", element: <p>Lista de clínicas</p> }],
          },
        ],
      },
    ],
    { initialEntries: [path] },
  );
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return {
    router,
    ...render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    ),
  };
}

beforeEach(() => {
  usePlatformSessionStore.setState({
    accessToken: null,
    email: null,
    sessionExpiresAt: null,
    status: "idle",
    expired: false,
  });
  useSessionStore.setState({ accessToken: null, user: null, status: "unauthenticated" });
});

describe("Acceso a la consola (add-platform-console)", () => {
  it("sin sesión de plataforma, una pantalla de la consola lleva a /platform/login", async () => {
    server.use(http.post("*/platform/auth/refresh", () => new HttpResponse(null, { status: 401 })));

    const { router } = renderConsoleAt("/platform/clinics");

    // Primer render del archivo: con la suite entera en paralelo tarda más de 1 s en montar.
    expect(await screen.findByText("Login de la consola", undefined, { timeout: 5000 })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/platform/login");
    expect(router.state.location.search).toBe(""); // nadie estaba trabajando: no se avisa de sesión vencida
  });

  it("con sesión de clínica pero sin la de plataforma, no entra ni muestra datos", async () => {
    useSessionStore.setState({
      accessToken: "clinica",
      user: {
        id: 1,
        email: "ana@clinica.test",
        fullName: "Ana",
        role: "ADMIN",
        organizationId: 5,
        organizationName: "Clínica",
        organizationSlug: "clinica",
      },
      status: "authenticated",
    });
    server.use(http.post("*/platform/auth/refresh", () => new HttpResponse(null, { status: 401 })));

    const { router } = renderConsoleAt("/platform/clinics");

    expect(await screen.findByText("Login de la consola")).toBeInTheDocument();
    expect(screen.queryByText("Lista de clínicas")).not.toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/platform/login");
    expect(useSessionStore.getState().accessToken).toBe("clinica"); // la sesión de la clínica no se toca
  });

  it("al recargar con la sesión de plataforma vigente, la restaura y se queda en la misma pantalla", async () => {
    let refreshes = 0;
    server.use(
      http.post("*/platform/auth/refresh", () => {
        refreshes += 1;
        return HttpResponse.json(PLATFORM_SESSION);
      }),
    );

    const { router } = renderConsoleAt("/platform/clinics");

    expect(await screen.findByText("Lista de clínicas")).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/platform/clinics");
    expect(refreshes).toBe(1);
    expect(usePlatformSessionStore.getState().email).toBe("root@dentdesk.test");
  });

  it("si la sesión vence mientras trabaja, lleva al login avisando", async () => {
    server.use(http.post("*/platform/auth/refresh", () => HttpResponse.json(PLATFORM_SESSION)));
    const { router } = renderConsoleAt("/platform/clinics");
    expect(await screen.findByText("Lista de clínicas")).toBeInTheDocument();

    usePlatformSessionStore.getState().expire();

    expect(await screen.findByText("Login de la consola")).toBeInTheDocument();
    expect(router.state.location.search).toBe("?expired=1");
  });

  it("al llegar desde la app de la clínica sin recargar, retira su marca", async () => {
    server.use(http.post("*/platform/auth/refresh", () => new HttpResponse(null, { status: 401 })));
    ThemeManager.apply({ light: { primary: "hsl(10 80% 40%)" }, dark: { primary: "hsl(10 80% 60%)" } } as never);
    const router = createMemoryRouter(
      [
        { path: "/", element: <p>App de la clínica</p> },
        {
          path: "/platform",
          element: <PlatformRootLayout />,
          children: [{ path: "login", element: <p>Login de la consola</p> }],
        },
      ],
      { initialEntries: ["/"] },
    );
    const queryClient = new QueryClient();
    render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
    expect(document.getElementById("odr-org-theme")).not.toBeNull();

    await act(() => router.navigate("/platform/login"));

    expect(document.getElementById("odr-org-theme")).toBeNull();
    expect(await screen.findByText("Login de la consola")).toBeInTheDocument();
  });
});
