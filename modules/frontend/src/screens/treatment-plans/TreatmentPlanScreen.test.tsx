import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import { http, HttpResponse } from "msw";
import { renderWithProviders } from "@/test/utils";
import { server } from "@/test/mocks/server";
import { useSessionStore } from "@/store/useSessionStore";
import { credentialHandlers, ENABLED, WITHOUT_CREDENTIAL } from "@/modules/staff/test/credentialApiMocks";
import { TreatmentPlanScreen } from "./TreatmentPlanScreen";

// Scenarios del plan de tratamiento en la interfaz (add-treatment-plans 4.3–4.5).
const SIGNER = { fullName: "Dra. Ríos", copNumber: "12345", licensedUntil: "2027-12-31" };

const ITEM_16 = {
  id: 11,
  procedureId: 1,
  procedureName: "Obturación simple",
  procedureCode: "D2140",
  price: 70,
  locationKind: "TOOTH",
  teeth: [16],
  surfaces: ["MESIAL", "OCLUSAL"],
  position: 0,
};
const ITEM_GENERAL = {
  id: 12,
  procedureId: 2,
  procedureName: "Profilaxis",
  price: 50,
  locationKind: "GENERAL",
  teeth: [],
  surfaces: [],
  position: 1,
};

function plan(status: string, items: object[], extra: object = {}) {
  const accepted = ["ACEPTADO", "FINALIZADO", "ABANDONADO"].includes(status);
  return {
    id: 7,
    patientId: 1,
    status,
    createdAt: "2026-12-01T15:00:00Z",
    blocks: [
      {
        id: 70,
        number: 1,
        status: accepted ? "ACEPTADO" : status === "ANULADO" ? "ANULADO" : status,
        total: 120,
        items,
        ...(accepted ? { acceptedAt: "2026-12-01T16:00:00Z", signer: SIGNER, approvedAmount: 120 } : {}),
      },
    ],
    ...(accepted ? { approvedAmount: 120, realizedAmount: 70, pendingAmount: 50 } : {}),
    ...extra,
  };
}

const PROCEDURES = [
  { id: 1, name: "Obturación simple", code: "D2140", price: 80, active: true },
  { id: 2, name: "Profilaxis", price: 50, active: true },
];

let plans: { current: object | null; history: object[]; enabledForTreatment: boolean };
let calls: Array<{ url: string; body: unknown }>;

beforeEach(() => {
  calls = [];
  plans = { current: null, history: [], enabledForTreatment: true };
  useSessionStore.getState().setSession("token", { id: 7, email: "dra@test.local" } as never);
  const record = async (request: Request) => {
    const text = await request.text();
    calls.push({ url: new URL(request.url).pathname, body: text ? JSON.parse(text) : null });
  };
  server.use(
    ...credentialHandlers({ current: ENABLED }).handlers,
    http.get("*/procedures", () => HttpResponse.json(PROCEDURES)),
    http.get("*/patients/1/treatment-plans", () => HttpResponse.json(plans)),
    http.post("*/patients/1/treatment-plans", async ({ request }) => {
      await record(request);
      return HttpResponse.json(plan("BORRADOR", []), { status: 201 });
    }),
    http.post("*/patients/1/treatment-plans/7/*", async ({ request }) => {
      await record(request);
      return HttpResponse.json(plan("BORRADOR", [ITEM_16]));
    }),
    http.delete("*/patients/1/treatment-plans/7/items/:itemId", async ({ request }) => {
      await record(request);
      return HttpResponse.json(plan("BORRADOR", []));
    }),
    http.post("*/patients/1/treatments", async ({ request }) => {
      await record(request);
      return HttpResponse.json({ id: 99 }, { status: 201 });
    }),
  );
});

afterEach(() => useSessionStore.getState().clear());

function renderScreen() {
  return renderWithProviders(
    <Routes>
      <Route path="/patients/:id/treatment-plan" element={<TreatmentPlanScreen />} />
    </Routes>,
    { initialEntries: ["/patients/1/treatment-plan"] },
  );
}

const lastCall = (suffix: string) => calls.filter((c) => c.url.endsWith(suffix)).at(-1);

describe("TreatmentPlanScreen", () => {
  it("sin capacidad clínica muestra el acceso denegado y no pide los planes", async () => {
    let asked = false;
    server.use(
      ...credentialHandlers({ current: WITHOUT_CREDENTIAL }).handlers,
      http.get("*/patients/1/treatment-plans", () => {
        asked = true;
        return HttpResponse.json(plans);
      }),
    );
    renderScreen();

    expect(await screen.findByText("Sin acceso al plan de tratamiento")).toBeInTheDocument();
    expect(asked).toBe(false);
  });

  it("sin plan vivo ofrece crearlo; sin Historia sellada, deshabilitado con el motivo", async () => {
    const user = userEvent.setup();
    renderScreen();
    await user.click(await screen.findByRole("button", { name: "Crear plan de tratamiento" }));
    await waitFor(() => expect(lastCall("/treatment-plans")).toBeDefined());
  });

  it("con la Historia sin sellar, crear queda deshabilitado", async () => {
    plans = { ...plans, enabledForTreatment: false };
    renderScreen();

    expect(await screen.findByText("Primero debe sellarse la Historia Clínica del paciente.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Crear plan de tratamiento" })).toBeDisabled();
  });

  it("en borrador agrega un ítem con el precio del tarifario precargado y ajustable", async () => {
    plans = { ...plans, current: plan("BORRADOR", []) };
    const user = userEvent.setup();
    renderScreen();

    expect(await screen.findByRole("button", { name: "Presentar" })).toBeDisabled();
    await user.click(screen.getByRole("button", { name: "Agregar ítem" }));
    const dialog = await screen.findByRole("dialog");
    await user.selectOptions(within(dialog).getByLabelText(/Procedimiento/), "1");
    const price = within(dialog).getByLabelText(/Precio/);
    await waitFor(() => expect(price).toHaveValue("80.00"));
    await user.clear(price);
    await user.type(price, "70");
    await user.click(within(dialog).getByRole("button", { name: "Guardar" }));

    await waitFor(() =>
      expect(lastCall("/items")?.body).toEqual({
        procedureId: 1,
        location: { kind: "GENERAL", teeth: [], surfaces: [] },
        price: 70,
      }),
    );
  });

  it("en borrador quita un ítem y presenta", async () => {
    plans = { ...plans, current: plan("BORRADOR", [ITEM_16]) };
    const user = userEvent.setup();
    renderScreen();

    await user.click(await screen.findByRole("button", { name: "Acciones de Obturación simple" }));
    await user.click(await screen.findByRole("menuitem", { name: "Quitar" }));
    await waitFor(() => expect(calls.some((c) => c.url.endsWith("/items/11"))).toBe(true));

    await user.click(screen.getByRole("button", { name: "Presentar" }));
    await waitFor(() => expect(lastCall("/present")).toBeDefined());
  });

  it("presentado: registrar la aceptación confirma el monto", async () => {
    plans = { ...plans, current: plan("PRESENTADO", [ITEM_16, ITEM_GENERAL]) };
    const user = userEvent.setup();
    renderScreen();

    expect(screen.queryByRole("button", { name: "Agregar ítem" })).not.toBeInTheDocument();
    await user.click(await screen.findByRole("button", { name: "Registrar aceptación" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText(/120\.00/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole("button", { name: "Registrar aceptación" }));
    await waitFor(() => expect(lastCall("/accept")).toBeDefined());
  });

  it("presentado: anular con motivo opcional", async () => {
    plans = { ...plans, current: plan("PRESENTADO", [ITEM_16]) };
    const user = userEvent.setup();
    renderScreen();

    await user.click(await screen.findByRole("button", { name: "Anular" }));
    const dialog = await screen.findByRole("dialog");
    await user.type(within(dialog).getByLabelText(/Motivo/), "lo pensará");
    await user.click(within(dialog).getByRole("button", { name: "Anular" }));
    await waitFor(() => expect(lastCall("/annul")?.body).toEqual({ reason: "lo pensará" }));
  });

  it("en curso muestra el avance y realiza un ítem pendiente enviando planItemId", async () => {
    plans = {
      ...plans,
      // Precio del presupuesto (45) distinto del tarifario (50): debe prevalecer el del ítem.
      current: plan("ACEPTADO", [{ ...ITEM_16, progress: "REALIZADO", treatmentId: 5 }, { ...ITEM_GENERAL, price: 45, progress: "PENDIENTE" }]),
    };
    const user = userEvent.setup();
    renderScreen();

    expect(await screen.findByRole("progressbar", { name: "Avance del plan" })).toHaveAttribute("aria-valuenow", "58");
    const items = screen.getByRole("list", { name: "Ítems del presupuesto" });
    expect(within(items).getByText("Realizado")).toBeInTheDocument();
    expect(within(items).getByText("Pendiente")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Finalizar" })).toBeDisabled();

    await user.click(screen.getByRole("button", { name: "Realizar" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("Profilaxis")).toBeInTheDocument();
    // El procedimiento queda fijo: no hay selector que lo cambie.
    expect(within(dialog).queryByLabelText(/Procedimiento/)).not.toBeInTheDocument();
    // Aun con el tarifario cargado, el importe sigue siendo el del presupuesto.
    await waitFor(() => expect(within(dialog).getByLabelText(/Importe/)).toHaveValue("45.00"));
    await user.click(within(dialog).getByRole("button", { name: "Registrar" }));
    await waitFor(() =>
      expect(lastCall("/treatments")?.body).toMatchObject({ procedureId: 2, planItemId: 12, price: 45 }),
    );
  });

  it("en curso, abandonar exige motivo", async () => {
    plans = { ...plans, current: plan("ACEPTADO", [{ ...ITEM_16, progress: "PENDIENTE" }]) };
    const user = userEvent.setup();
    renderScreen();

    await user.click(await screen.findByRole("button", { name: "Abandonar" }));
    const dialog = await screen.findByRole("dialog");
    await user.click(within(dialog).getByRole("button", { name: "Abandonar" }));
    expect(await within(dialog).findByText("El motivo es obligatorio")).toBeInTheDocument();
    expect(lastCall("/abandon")).toBeUndefined();

    await user.type(within(dialog).getByLabelText(/Motivo/), "no volvió");
    await user.click(within(dialog).getByRole("button", { name: "Abandonar" }));
    await waitFor(() => expect(lastCall("/abandon")?.body).toEqual({ reason: "no volvió" }));
  });

  it("con todo realizado, finalizar pide confirmación", async () => {
    plans = {
      ...plans,
      current: plan("ACEPTADO", [{ ...ITEM_16, progress: "REALIZADO" }, { ...ITEM_GENERAL, progress: "REALIZADO" }]),
    };
    const user = userEvent.setup();
    renderScreen();

    await user.click(await screen.findByRole("button", { name: "Finalizar" }));
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Finalizar" }));
    await waitFor(() => expect(lastCall("/finalize")).toBeDefined());
  });

  it("no ofrece copiar un plan sin nada que rehacer", async () => {
    plans = {
      ...plans,
      history: [
        plan("ANULADO", []),
        plan("ABANDONADO", [{ ...ITEM_16, progress: "REALIZADO" }], { id: 8, closeReason: "se mudó" }),
      ],
    };
    const user = userEvent.setup();
    renderScreen();

    await user.click(await screen.findByText(/Historial \(2\)/));
    expect(screen.queryByRole("button", { name: "Copiar a un plan nuevo" })).not.toBeInTheDocument();
  });

  it("un plan abandonado del historial se copia a uno nuevo", async () => {
    plans = {
      ...plans,
      history: [plan("ABANDONADO", [{ ...ITEM_16, progress: "PENDIENTE" }], { closeReason: "no volvió" })],
    };
    const user = userEvent.setup();
    renderScreen();

    await user.click(await screen.findByText(/Historial \(1\)/));
    expect(screen.getByText("Motivo: no volvió")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Copiar a un plan nuevo" }));
    await waitFor(() => expect(lastCall("/treatment-plans")?.body).toEqual({ copyFromPlanId: 7 }));
  });

  // update-treatment-plans-printable-budget 3.5: qué planes ofrecen imprimir su presupuesto.
  it("ofrece imprimir el presupuesto de un plan presentado, con el enlace a su documento", async () => {
    plans = { ...plans, current: plan("PRESENTADO", [ITEM_16]) };
    renderScreen();

    const link = await screen.findByRole("link", { name: "Imprimir presupuesto" });
    expect(link).toHaveAttribute("href", "/patients/1/treatment-plan/7/budget");
  });

  it("ofrece imprimir un finalizado y un abandonado del historial", async () => {
    plans = {
      ...plans,
      history: [
        plan("FINALIZADO", [{ ...ITEM_16, progress: "REALIZADO" }]),
        plan("ABANDONADO", [ITEM_16], { id: 8, closeReason: "se mudó" }),
      ],
    };
    const user = userEvent.setup();
    renderScreen();

    await user.click(await screen.findByText(/Historial \(2\)/));
    const links = screen.getAllByRole("link", { name: "Imprimir presupuesto" });
    expect(links.map((l) => l.getAttribute("href"))).toEqual([
      "/patients/1/treatment-plan/7/budget",
      "/patients/1/treatment-plan/8/budget",
    ]);
  });

  it("no ofrece imprimir un borrador ni un anulado", async () => {
    plans = { ...plans, current: plan("BORRADOR", [ITEM_16]), history: [plan("ANULADO", [ITEM_16], { id: 8 })] };
    const user = userEvent.setup();
    renderScreen();

    await user.click(await screen.findByText(/Historial \(1\)/));
    expect(screen.queryByRole("link", { name: "Imprimir presupuesto" })).not.toBeInTheDocument();
  });
});
