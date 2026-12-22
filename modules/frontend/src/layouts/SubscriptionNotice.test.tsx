import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { QueryClientProvider, useMutation } from "@tanstack/react-query";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { http, HttpResponse } from "msw";
import { server } from "@/test/mocks/server";
import { AppLayout } from "@/layouts/AppLayout";
import type { SubscriptionStatusResponse } from "@/modules/core/services/generated/model";
import { customInstance } from "@/modules/core/config/httpClient";
import { createQueryClient } from "@/modules/subscriptions/utils/createQueryClient";
import { useSessionStore } from "@/store/useSessionStore";

// Scenarios de "Aviso de vencimiento y de solo lectura" (add-subscriptions 5.2), en el shell real y con el mismo
// `QueryClient` que arma `main.tsx`.

const ACTIVE: SubscriptionStatusResponse = {
  state: "ACTIVE",
  trialEndsOn: "2026-11-30",
  coveredUntil: "2027-01-15",
  readOnlyFrom: "2027-01-23",
  daysLeft: 8,
  expiresSoon: false,
  planCode: "BASIC",
  planName: "Básico",
};

let readOnly: boolean;
let status: SubscriptionStatusResponse;
let detailRequests: number;
let ownOnErrorRan: boolean;

beforeEach(() => {
  readOnly = false;
  status = ACTIVE;
  detailRequests = 0;
  ownOnErrorRan = false;
  server.use(
    http.get("*/organizations/me/branding", () => HttpResponse.json({})),
    http.get("*/organizations/me/subscription", () => HttpResponse.json({ readOnly, modules: [] })),
    http.get("*/organizations/me/subscription/detail", () => {
      detailRequests++;
      return HttpResponse.json({ status, periods: [], plans: [] });
    }),
  );
});

afterEach(() => useSessionStore.setState({ accessToken: null, user: null, status: "unauthenticated" }));

/** Una escritura cualquiera de otro módulo, con su propio `onError`. */
function SaveButton() {
  const save = useMutation({
    mutationFn: () => customInstance<void>({ url: "/patients", method: "POST", data: {} }),
    onError: () => {
      ownOnErrorRan = true;
    },
  });
  return <button onClick={() => save.mutate()}>Guardar</button>;
}

function renderShell(role: "ADMIN" | "MEMBER", path = "/") {
  useSessionStore.setState({
    accessToken: "t",
    user: { id: 1, email: "a@b.test", fullName: "Ana", role, organizationId: 5, organizationName: "Clínica" } as never,
    status: "authenticated",
  });
  const router = createMemoryRouter(
    [{ element: <AppLayout />, children: [{ path: "/", element: <SaveButton /> }, { path: "/settings/subscription", element: <p>Suscripción</p> }] }],
    { initialEntries: [path] },
  );
  const queryClient = createQueryClient();
  render(
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return queryClient;
}

const notice = () => screen.queryByRole("region", { name: "Aviso de suscripción" });

/** Espera a que las consultas terminen, para poder afirmar que NO hay aviso. */
async function settled(queryClient: ReturnType<typeof createQueryClient>) {
  await waitFor(() => {
    expect(queryClient.getQueryCache().findAll({ queryKey: ["subscription"] }).length).toBeGreaterThan(0);
    expect(queryClient.isFetching({ queryKey: ["subscription"] })).toBe(0);
  });
}

describe("Aviso de vencimiento y de solo lectura", () => {
  it("faltan 8 días: el ADMIN no ve ningún aviso", async () => {
    await settled(renderShell("ADMIN"));
    expect(detailRequests).toBe(1);
    expect(notice()).not.toBeInTheDocument();
  });

  it("faltan 7 días: el ADMIN ve cuándo vence y cómo llegar a la suscripción", async () => {
    status = { ...ACTIVE, daysLeft: 7, expiresSoon: true };
    renderShell("ADMIN");
    const region = await screen.findByRole("region", { name: "Aviso de suscripción" });
    expect(region).toHaveTextContent(/Tu suscripción vence el 15 .*2027/);
    expect(region).toHaveTextContent(/desde el 23 .*2027 la clínica quedará en solo lectura/);
    expect(within(region).getByRole("link", { name: "Ver suscripción" })).toHaveAttribute("href", "/settings/subscription");
    expect(region).toHaveClass("print:hidden");
  });

  it("la prueba por terminar se nombra como prueba", async () => {
    status = { ...ACTIVE, state: "TRIAL", planCode: undefined, planName: undefined, expiresSoon: true };
    renderShell("ADMIN");
    expect(await screen.findByText(/Tu prueba gratis termina el 15/)).toBeInTheDocument();
  });

  it("ya pagó por adelantado: en prueba y cubierta después, sin aviso", async () => {
    status = { ...ACTIVE, state: "TRIAL", trialEndsOn: "2026-12-21", daysLeft: 34, expiresSoon: false };
    await settled(renderShell("ADMIN"));
    expect(notice()).not.toBeInTheDocument();
  });

  it("en gracia: el ADMIN ve que venció y desde cuándo quedará en solo lectura", async () => {
    status = { ...ACTIVE, state: "GRACE", daysLeft: -2 };
    renderShell("ADMIN");
    const region = await screen.findByRole("region", { name: "Aviso de suscripción" });
    expect(region).toHaveTextContent(/Tu suscripción venció el 15 .*2027/);
    expect(region).toHaveTextContent(/Desde el 23 .*2027/);
  });

  it("personal durante la gracia: no ve aviso ni pide las fechas", async () => {
    status = { ...ACTIVE, state: "GRACE", daysLeft: -2 };
    await settled(renderShell("MEMBER"));
    expect(notice()).not.toBeInTheDocument();
    expect(detailRequests).toBe(0);
  });

  it("personal en solo lectura: ve el aviso, sin montos ni fechas ni enlace", async () => {
    readOnly = true;
    renderShell("MEMBER");
    const region = await screen.findByRole("region", { name: "Aviso de suscripción" });
    expect(region).toHaveTextContent("La clínica está en solo lectura");
    expect(region).toHaveTextContent("Habla con el administrador de tu clínica");
    expect(region).not.toHaveTextContent(/S\/|\d/);
    expect(within(region).queryByRole("link")).not.toBeInTheDocument();
  });

  it("pasa a solo lectura con la app abierta: el rechazo trae el aviso sin recargar, con el onError propio de la mutación", async () => {
    server.use(
      http.post("*/patients", () => {
        readOnly = true;
        return HttpResponse.json(
          { type: "/errors/subscription-read-only", status: 403, detail: "La clínica está en solo lectura." },
          { status: 403 },
        );
      }),
    );
    await settled(renderShell("MEMBER"));
    expect(notice()).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Guardar" }));
    expect(await screen.findByRole("region", { name: "Aviso de suscripción" })).toBeInTheDocument();
    expect(ownOnErrorRan).toBe(true);
  });

  it("otro rechazo no vuelve a pedir la suscripción", async () => {
    server.use(http.post("*/patients", () => HttpResponse.json({ type: "/errors/forbidden", status: 403 }, { status: 403 })));
    const queryClient = renderShell("ADMIN");
    await settled(queryClient);
    await userEvent.click(screen.getByRole("button", { name: "Guardar" }));
    await waitFor(() => expect(ownOnErrorRan).toBe(true));
    await settled(queryClient);
    expect(detailRequests).toBe(1);
  });

  it("en la pantalla de suscripción: sin el aviso que ya dice la tarjeta de estado", async () => {
    status = { ...ACTIVE, daysLeft: 7, expiresSoon: true };
    await settled(renderShell("ADMIN", "/settings/subscription"));
    expect(notice()).not.toBeInTheDocument();
  });

  it("en la pantalla de suscripción y en solo lectura: el aviso queda, sin enlazar a la misma pantalla", async () => {
    readOnly = true;
    renderShell("ADMIN", "/settings/subscription");
    const region = await screen.findByRole("region", { name: "Aviso de suscripción" });
    expect(region).toHaveTextContent("La clínica está en solo lectura");
    expect(within(region).queryByRole("link")).not.toBeInTheDocument();
  });

  it("si la consulta falla, no se muestra nada", async () => {
    server.use(
      http.get("*/organizations/me/subscription", () => new HttpResponse(null, { status: 500 })),
      http.get("*/organizations/me/subscription/detail", () => new HttpResponse(null, { status: 500 })),
    );
    await settled(renderShell("ADMIN"));
    expect(notice()).not.toBeInTheDocument();
  });
});
