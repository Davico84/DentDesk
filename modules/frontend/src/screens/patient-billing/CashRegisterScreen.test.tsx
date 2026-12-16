import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { fireEvent, render, screen, within } from "@testing-library/react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { createMemoryRouter, RouterProvider } from "react-router-dom";
import { http, HttpResponse } from "msw";
import { server } from "@/test/mocks/server";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { addDays } from "@/modules/core/utils/clinicTime";
import { appRoutes } from "@/routes";
import { useSessionStore } from "@/store/useSessionStore";

// Scenarios de "Caja del día" en la interfaz, con las rutas reales (add-patient-billing 5.1).
const TODAY = clinicToday();
const YESTERDAY = addDays(TODAY, -1);

function payment(id: number, amount: number, method: string, extra: object = {}) {
  return {
    id,
    patientId: id,
    patientName: `Paciente ${id}`,
    amount,
    method,
    paidOn: TODAY,
    registeredAt: `${TODAY}T15:00:00Z`,
    registeredByName: "Ana Recepción",
    ...extra,
  };
}

const ANNULMENT = { reason: "monto equivocado", annulledByName: "Admin", annulledAt: `${TODAY}T16:00:00Z` };

let registers: Record<string, object>;
let requestedDates: (string | null)[];

beforeEach(() => {
  requestedDates = [];
  registers = {
    [TODAY]: {
      date: TODAY,
      total: 350,
      totalsByMethod: [
        { method: "CASH", total: 150 },
        { method: "YAPE", total: 200 },
      ],
      payments: [
        payment(1, 100, "CASH"),
        payment(2, 50, "CASH"),
        payment(3, 200, "YAPE", { reference: "8812" }),
        payment(4, 70, "CARD", { annulment: ANNULMENT }),
      ],
      previousDayAnnulments: [payment(5, 80, "PLIN", { paidOn: YESTERDAY, annulment: ANNULMENT })],
    },
  };
  server.use(
    http.get("*/cash-register", ({ request }) => {
      const date = new URL(request.url).searchParams.get("date");
      requestedDates.push(date);
      return HttpResponse.json(
        registers[date ?? ""] ?? { date, total: 0, totalsByMethod: [], payments: [], previousDayAnnulments: [] },
      );
    }),
  );
});

afterEach(() => useSessionStore.setState({ accessToken: null, user: null, status: "unauthenticated" }));

function renderCash(role: "ADMIN" | "MEMBER") {
  useSessionStore.setState({
    accessToken: "t",
    user: { id: 1, email: "a@b.test", fullName: "Ana", role, organizationId: 5, organizationName: "Clínica" } as never,
    status: "authenticated",
  });
  const router = createMemoryRouter(appRoutes, { initialEntries: ["/cash-register"] });
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
}

describe("Caja del día", () => {
  // Scenarios: Pagos de hoy · Pago de hoy anulado · Hoy se anuló un pago de ayer
  it("abre con la fecha de hoy: totales, pagos y, aparte, las anulaciones de días anteriores", async () => {
    renderCash("ADMIN");
    const totals = await screen.findByRole("region", { name: "Totales del día" });
    expect(totals).toHaveTextContent(/Total.*350\.00.*3 pagos.*Efectivo.*150\.00.*2 pagos.*Yape.*200\.00.*1 pago/);
    expect(requestedDates).toEqual([TODAY]);
    expect(screen.getByLabelText("Fecha")).toHaveValue(TODAY);

    const rows = within(screen.getByRole("list", { name: "Pagos del día" })).getAllByRole("listitem");
    expect(rows).toHaveLength(4);
    expect(rows[2]).toHaveTextContent(/Paciente 3.*200\.00.*Yape · ref\. 8812.*10:00 · Ana Recepción/);
    expect(rows[3]).toHaveTextContent(/Anulado: monto equivocado.*Admin/);
    expect(within(rows[0]).getByRole("link", { name: "Paciente 1" })).toHaveAttribute("href", "/patients/1/account");

    const previous = within(screen.getByRole("list", { name: "Anulaciones de días anteriores" })).getAllByRole("listitem");
    expect(previous).toHaveLength(1);
    expect(previous[0]).toHaveTextContent("Paciente 5");
  });

  // Scenarios: Otra fecha · Día sin pagos
  it("otra fecha muestra ese día; sin pagos, vacía con total cero", async () => {
    renderCash("ADMIN");
    await screen.findByRole("region", { name: "Totales del día" });
    fireEvent.change(screen.getByLabelText("Fecha"), { target: { value: YESTERDAY } });
    expect(await screen.findByText("Sin pagos")).toBeInTheDocument();
    expect(screen.getByRole("region", { name: "Totales del día" })).toHaveTextContent(/Total.*0\.00.*0 pagos/);
    expect(requestedDates).toEqual([TODAY, YESTERDAY]);
  });

  // Scenario: Fecha futura
  it("una fecha futura o sin completar se señala y no se pide", async () => {
    renderCash("ADMIN");
    await screen.findByRole("region", { name: "Totales del día" });
    const input = screen.getByLabelText("Fecha");
    expect(input).toHaveAttribute("max", TODAY);
    fireEvent.change(input, { target: { value: addDays(TODAY, 1) } });
    expect(screen.getByRole("alert")).toHaveTextContent("La fecha no puede ser posterior a hoy");
    fireEvent.change(input, { target: { value: "" } });
    expect(screen.getByRole("alert")).toHaveTextContent("Elige una fecha válida");
    expect(requestedDates).toEqual([TODAY]);
  });

  it("si no carga, lo dice", async () => {
    server.use(http.get("*/cash-register", () => HttpResponse.json({ status: 500 }, { status: 500 })));
    renderCash("ADMIN");
    expect(await screen.findByText("No pudimos cargar la caja")).toBeInTheDocument();
  });

  // Scenario: Un miembro que no es ADMIN
  it("un MEMBER no la ve en el menú ni entra por la URL", async () => {
    renderCash("MEMBER");
    expect(await screen.findByRole("link", { name: "Pacientes" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Caja" })).not.toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Caja" })).not.toBeInTheDocument();
    expect(requestedDates).toEqual([]);
  });
});
