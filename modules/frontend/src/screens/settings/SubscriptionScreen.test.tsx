import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { render, screen, within } from "@testing-library/react";
import { QueryClientProvider } from "@tanstack/react-query";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { delay, http, HttpResponse } from "msw";
import { server } from "@/test/mocks/server";
import type { SubscriptionDetailResponse } from "@/modules/core/services/generated/model";
import { createQueryClient } from "@/modules/subscriptions/utils/createQueryClient";
import { appRoutes } from "@/routes";
import { useSessionStore } from "@/store/useSessionStore";

// Scenarios de "Pantalla de suscripción" y "Precio de lista" en la interfaz, con las rutas reales (add-subscriptions 5.3).

const PAID: SubscriptionDetailResponse = {
  status: {
    state: "ACTIVE",
    trialEndsOn: "2026-11-30",
    coveredUntil: "2027-01-15",
    readOnlyFrom: "2027-01-23",
    daysLeft: 28,
    expiresSoon: false,
    planCode: "BASIC",
    planName: "Básico",
  },
  periods: [
    {
      id: 3,
      kind: "PAYMENT",
      planName: "Básico",
      coversFrom: "2026-12-16",
      coversUntil: "2027-01-15",
      amount: 120,
      operationNumber: "00451287",
      annulled: false,
    },
  ],
  plans: [{ code: "BASIC", name: "Básico", listPrice: 130 }],
};

let detail: SubscriptionDetailResponse;
let readOnly: boolean;
let detailRequests: number;

beforeEach(() => {
  detail = PAID;
  readOnly = false;
  detailRequests = 0;
  server.use(
    http.get("*/organizations/me/branding", () => HttpResponse.json({})),
    http.get("*/organizations/me/subscription", () => HttpResponse.json({ readOnly, modules: [] })),
    http.get("*/organizations/me/subscription/detail", () => {
      detailRequests++;
      return HttpResponse.json(detail);
    }),
  );
});

afterEach(() => useSessionStore.setState({ accessToken: null, user: null, status: "unauthenticated" }));

function renderScreen(role: "ADMIN" | "MEMBER" = "ADMIN") {
  useSessionStore.setState({
    accessToken: "t",
    user: { id: 1, email: "a@b.test", fullName: "Ana", role, organizationId: 5, organizationName: "Clínica" } as never,
    status: "authenticated",
  });
  const router = createMemoryRouter(appRoutes, { initialEntries: ["/settings/subscription"] });
  render(
    <QueryClientProvider client={createQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
}

const main = () => within(screen.getByRole("main"));

describe("Pantalla de suscripción", () => {
  it("clínica al día: estado, hasta cuándo, plan y pago con su monto", async () => {
    renderScreen();
    expect(await main().findByText("Al día")).toBeInTheDocument();
    expect(main().getByText("Cubierta hasta").nextElementSibling).toHaveTextContent(/15 .*2027/);
    expect(main().getByText("Plan").nextElementSibling).toHaveTextContent("Básico");
    const payment = within(main().getByRole("list", { name: "Pagos y cortesías" })).getByRole("listitem");
    expect(payment).toHaveTextContent(/S\/\s120\.00/);
    expect(payment).toHaveTextContent("operación 00451287");
  });

  it("por vencer: la insignia avisa en lugar de decir al día", async () => {
    detail = { ...PAID, status: { ...PAID.status, daysLeft: 5, expiresSoon: true } };
    renderScreen();
    expect(await main().findByText("Vence pronto")).toBeInTheDocument();
    expect(main().queryByText("Al día")).not.toBeInTheDocument();
  });

  it("en prueba sin pagos: cuántos días quedan, qué pasa al terminar y cómo pagar", async () => {
    detail = {
      ...PAID,
      status: { ...PAID.status, state: "TRIAL", planCode: undefined, planName: undefined, daysLeft: 12 },
      periods: [],
    };
    renderScreen();
    expect(await main().findByText("En prueba")).toBeInTheDocument();
    expect(main().getByText("Quedan 12 días")).toBeInTheDocument();
    expect(main().getByText(/desde el 23 .*2027 la clínica quedará en solo lectura/)).toBeInTheDocument();
    expect(main().getByRole("link", { name: /soporte por WhatsApp/ })).toBeInTheDocument();
    expect(main().getByText("Aún no hay pagos")).toBeInTheDocument();
  });

  it("un pago anulado se ve marcado como anulado", async () => {
    detail = { ...PAID, periods: [{ ...PAID.periods[0], annulled: true }] };
    renderScreen();
    expect(await main().findByText("Anulado")).toBeInTheDocument();
  });

  it("una cortesía se muestra sin costo", async () => {
    detail = {
      ...PAID,
      periods: [{ id: 4, kind: "COURTESY", coversFrom: "2027-01-16", coversUntil: "2027-01-20", annulled: false }],
    };
    renderScreen();
    expect(await main().findByText("Cortesía")).toBeInTheDocument();
    expect(main().getByText("Sin costo")).toBeInTheDocument();
  });

  it("disponible en solo lectura: estado y cómo pagar", async () => {
    readOnly = true;
    detail = { ...PAID, status: { ...PAID.status, state: "READ_ONLY", daysLeft: -20 } };
    renderScreen();
    expect(await main().findByText("Solo lectura")).toBeInTheDocument();
    expect(main().getByText("Venció el").nextElementSibling).toHaveTextContent(/15 .*2027/);
    expect(main().getByRole("heading", { name: "Cómo pagar" })).toBeInTheDocument();
  });

  it("un MEMBER no entra por la dirección, no ve la sección y no se piden los datos", async () => {
    renderScreen("MEMBER");
    expect(await screen.findByRole("navigation", { name: "Principal" })).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Suscripción" })).not.toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Suscripción" })).not.toBeInTheDocument();
    expect(detailRequests).toBe(0);
  });

  it("muestra el precio mensual del plan", async () => {
    renderScreen();
    expect(await main().findByRole("list", { name: "Planes disponibles" })).toHaveTextContent(/Plan Básico\s*S\/\s130\.00 al mes/);
  });

  it("sin precio invita a consultarlo, nunca S/ 0.00", async () => {
    detail = { ...PAID, periods: [], plans: [{ code: "BASIC", name: "Básico" }] };
    renderScreen();
    expect(await main().findByText("Consulta el precio")).toBeInTheDocument();
    expect(main().queryByText(/S\/\s*0/)).not.toBeInTheDocument();
  });

  it("mientras carga muestra el esqueleto", async () => {
    server.use(
      http.get("*/organizations/me/subscription/detail", async () => {
        await delay("infinite");
      }),
    );
    renderScreen();
    expect(await screen.findByRole("status", { name: "Cargando la suscripción" })).toBeInTheDocument();
  });

  it("si falla, lo dice", async () => {
    server.use(http.get("*/organizations/me/subscription/detail", () => new HttpResponse(null, { status: 500 })));
    renderScreen();
    expect(await screen.findByText("No pudimos cargar tu suscripción")).toBeInTheDocument();
  });
});
