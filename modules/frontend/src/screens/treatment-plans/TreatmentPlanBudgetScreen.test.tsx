import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import { http, HttpResponse } from "msw";
import { renderWithProviders } from "@/test/utils";
import { server } from "@/test/mocks/server";
import { useSessionStore } from "@/store/useSessionStore";
import { credentialHandlers, ENABLED, WITHOUT_CREDENTIAL } from "@/modules/staff/test/credentialApiMocks";
import { TreatmentPlanBudgetScreen } from "./TreatmentPlanBudgetScreen";

// Scenarios "Presupuesto imprimible" en la interfaz (update-treatment-plans-printable-budget 3.5).
const PATIENT = {
  id: 1,
  fullName: "Ana Torres",
  documentType: "DNI",
  document: "45678912",
  birthDate: "1990-05-10",
  status: "ACTIVE",
};

const ITEM = {
  id: 11,
  procedureId: 1,
  procedureName: "Resina simple",
  price: 120,
  locationKind: "TOOTH",
  teeth: [16],
  surfaces: ["MESIAL"],
  position: 0,
};

function plan(id: number, status: string) {
  const accepted = ["ACEPTADO", "FINALIZADO", "ABANDONADO"].includes(status);
  return {
    id,
    patientId: 1,
    status,
    createdAt: "2026-12-01T15:00:00Z",
    blocks: [
      {
        id: id * 10,
        number: 1,
        status: accepted ? "ACEPTADO" : status,
        ...(status === "BORRADOR" ? {} : { presentedAt: "2026-12-02T15:00:00Z" }),
        total: 120,
        items: [ITEM],
        ...(accepted
          ? { acceptedAt: "2026-12-03T15:00:00Z", approvedAmount: 120, signer: { fullName: "Dra. Ríos", copNumber: "12345" } }
          : {}),
      },
    ],
  };
}

let plans: { current: object | null; history: object[]; enabledForTreatment: boolean };
let mutations: string[];
const onRequest = ({ request }: { request: Request }) => {
  if (request.method !== "GET") mutations.push(`${request.method} ${new URL(request.url).pathname}`);
};

beforeEach(() => {
  mutations = [];
  plans = { current: plan(7, "PRESENTADO"), history: [], enabledForTreatment: true };
  useSessionStore
    .getState()
    .setSession("token", { id: 7, email: "dra@test.local", organizationName: "Clínica Sonrisas" } as never);
  server.events.on("request:start", onRequest);
  server.use(
    ...credentialHandlers({ current: ENABLED }).handlers,
    http.get("*/patients/1", () => HttpResponse.json(PATIENT)),
    http.get("*/patients/1/treatment-plans", () => HttpResponse.json(plans)),
  );
});

afterEach(() => {
  server.events.removeListener("request:start", onRequest);
  useSessionStore.getState().clear();
  vi.restoreAllMocks();
});

function renderBudget(planId = 7) {
  return renderWithProviders(
    <Routes>
      <Route path="/patients/:id/treatment-plan/:planId/budget" element={<TreatmentPlanBudgetScreen />} />
    </Routes>,
    { initialEntries: [`/patients/1/treatment-plan/${planId}/budget`] },
  );
}

describe("TreatmentPlanBudgetScreen", () => {
  it("plan presentado: muestra el documento con la clínica y el paciente", async () => {
    renderBudget();

    expect(await screen.findByRole("article", { name: "Presupuesto" })).toBeInTheDocument();
    expect(screen.getByText("Clínica Sonrisas")).toBeInTheDocument();
    expect(screen.getByText("Ana Torres")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Volver al plan" })).toHaveAttribute("href", "/patients/1/treatment-plan");
  });

  it("imprimir abre el diálogo del navegador y no modifica el plan", async () => {
    const print = vi.spyOn(window, "print").mockImplementation(() => {});
    const user = userEvent.setup();
    renderBudget();

    await user.click(await screen.findByRole("button", { name: "Imprimir" }));
    expect(print).toHaveBeenCalledTimes(1);
    expect(mutations).toEqual([]);
  });

  it("no abre el diálogo de impresión solo al cargar", async () => {
    const print = vi.spyOn(window, "print").mockImplementation(() => {});
    renderBudget();

    await screen.findByRole("article", { name: "Presupuesto" });
    expect(print).not.toHaveBeenCalled();
  });

  it("un finalizado y un abandonado del historial muestran su documento con el estado", async () => {
    plans = { current: null, history: [plan(8, "FINALIZADO"), plan(9, "ABANDONADO")], enabledForTreatment: true };
    const { unmount } = renderBudget(8);
    expect(await screen.findByText("Finalizado")).toBeInTheDocument();
    unmount();

    renderBudget(9);
    expect(await screen.findByText("Abandonado")).toBeInTheDocument();
  });

  it("un plan en borrador o anulado: presupuesto no encontrado y sin botón de imprimir", async () => {
    plans = { current: plan(7, "BORRADOR"), history: [plan(8, "ANULADO")], enabledForTreatment: true };
    const { unmount } = renderBudget(7);
    expect(await screen.findByText("Presupuesto no encontrado")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Imprimir" })).not.toBeInTheDocument();
    unmount();

    renderBudget(8);
    expect(await screen.findByText("Presupuesto no encontrado")).toBeInTheDocument();
  });

  it("un plan que no es de este paciente: presupuesto no encontrado", async () => {
    renderBudget(99);

    expect(await screen.findByText("Presupuesto no encontrado")).toBeInTheDocument();
  });

  it("un paciente que no existe (404): presupuesto no encontrado, no un error de red", async () => {
    server.use(
      http.get("*/patients/1", () => HttpResponse.json({ status: 404 }, { status: 404 })),
      http.get("*/patients/1/treatment-plans", () => HttpResponse.json({ status: 404 }, { status: 404 })),
    );
    renderBudget();

    expect(await screen.findByText("Presupuesto no encontrado")).toBeInTheDocument();
    expect(screen.queryByText("No pudimos cargar el presupuesto")).not.toBeInTheDocument();
  });

  it("si falla la red o el servidor: error de carga, no 'no encontrado'", async () => {
    server.use(http.get("*/patients/1/treatment-plans", () => HttpResponse.json({ status: 500 }, { status: 500 })));
    renderBudget();

    expect(await screen.findByText("No pudimos cargar el presupuesto")).toBeInTheDocument();
    expect(screen.queryByText("Presupuesto no encontrado")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Imprimir" })).not.toBeInTheDocument();
  });

  it("sin capacidad clínica: acceso denegado, sin pedir los planes ni mostrar datos del plan", async () => {
    let asked = false;
    server.use(
      ...credentialHandlers({ current: WITHOUT_CREDENTIAL }).handlers,
      http.get("*/patients/1/treatment-plans", () => {
        asked = true;
        return HttpResponse.json(plans);
      }),
    );
    renderBudget();

    expect(await screen.findByText("Sin acceso al plan de tratamiento")).toBeInTheDocument();
    expect(asked).toBe(false);
    expect(screen.queryByRole("article", { name: "Presupuesto" })).not.toBeInTheDocument();
    expect(screen.queryByText("Resina simple")).not.toBeInTheDocument();
  });

  it("si el servidor deniega por capacidad (403), acceso denegado con el motivo", async () => {
    server.use(
      http.get("*/patients/1/treatment-plans", () =>
        HttpResponse.json(
          { type: "/errors/clinical-capacity-required", status: 403, reason: "REVOKED" },
          { status: 403 },
        ),
      ),
    );
    renderBudget();

    expect(await screen.findByText(/La clínica retiró tu capacidad clínica/)).toBeInTheDocument();
    expect(screen.queryByRole("article", { name: "Presupuesto" })).not.toBeInTheDocument();
  });
});
