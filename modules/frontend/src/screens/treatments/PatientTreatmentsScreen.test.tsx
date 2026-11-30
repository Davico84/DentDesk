import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import { http, HttpResponse } from "msw";
import { renderWithProviders } from "@/test/utils";
import { server } from "@/test/mocks/server";
import { useSessionStore } from "@/store/useSessionStore";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { credentialHandlers, ENABLED, WITHOUT_CREDENTIAL } from "@/modules/staff/test/credentialApiMocks";
import { PatientTreatmentsScreen } from "./PatientTreatmentsScreen";

// Scenarios de tratamientos en la interfaz (add-treatments 5.2–5.4).
const SIGNER = { fullName: "Dra. Ríos", copNumber: "12345", licensedUntil: "2027-12-31" };

const REGISTERED = {
  id: 100,
  patientId: 1,
  procedureId: 1,
  procedureName: "Obturación simple",
  procedureCode: "D2140",
  price: 80,
  performedOn: "2026-11-20",
  locationKind: "TOOTH",
  teeth: [16],
  surfaces: ["MESIAL", "OCLUSAL"],
  signedByUserId: 7,
  signer: SIGNER,
  registeredAt: "2026-11-20T15:00:00Z",
  status: "REGISTRADO",
};

const ANNULLED = {
  ...REGISTERED,
  id: 101,
  locationKind: "TOOTH_RANGE",
  teeth: [14, 15, 16],
  surfaces: [],
  price: 30,
  status: "ANULADO",
  annulment: { reason: "pieza equivocada", signedByUserId: 7, signer: SIGNER, annulledAt: "2026-11-21T15:00:00Z" },
};

const PROCEDURES = [{ id: 1, name: "Obturación simple", code: "D2140", price: 80, active: true }];

let registeredBody: Record<string, unknown> | null;
let annulBody: Record<string, unknown> | null;

beforeEach(() => {
  registeredBody = null;
  annulBody = null;
  useSessionStore.getState().setSession("token", { id: 7, email: "autor@test.local" } as never);
  server.use(
    ...credentialHandlers({ current: ENABLED }).handlers,
    http.get("*/procedures", () => HttpResponse.json(PROCEDURES)),
    http.get("*/patients/1/treatments", () =>
      HttpResponse.json({ items: [REGISTERED, ANNULLED], totalRegistered: 80, enabledForTreatment: true })),
    http.post("*/patients/1/treatments", async ({ request }) => {
      registeredBody = (await request.json()) as Record<string, unknown>;
      return HttpResponse.json(REGISTERED, { status: 201 });
    }),
    http.post("*/patients/1/treatments/100/annulment", async ({ request }) => {
      annulBody = (await request.json()) as Record<string, unknown>;
      return HttpResponse.json({ ...REGISTERED, status: "ANULADO" }, { status: 201 });
    }),
  );
});

afterEach(() => useSessionStore.getState().clear());

function renderScreen() {
  return renderWithProviders(
    <Routes>
      <Route path="/patients/:id/treatments" element={<PatientTreatmentsScreen />} />
    </Routes>,
    { initialEntries: ["/patients/1/treatments"] },
  );
}

async function openRegister() {
  const user = userEvent.setup();
  renderScreen();
  await screen.findByRole("list", { name: "Tratamientos realizados" });
  await user.click(screen.getByRole("button", { name: "Registrar tratamiento" }));
  return { user, dialog: await screen.findByRole("dialog") };
}

describe("PatientTreatmentsScreen", () => {
  it("lista los tratamientos con ubicación legible, firmante y total; el anulado se distingue", async () => {
    renderScreen();

    const list = await screen.findByRole("list", { name: "Tratamientos realizados" });
    const items = within(list).getAllByRole("listitem");
    expect(within(items[0]).getByText(/16 · M O/)).toBeInTheDocument();
    expect(within(items[0]).getByText(/Dra\. Ríos \(COP 12345\)/)).toBeInTheDocument();
    expect(within(items[1]).getByText(/14–15–16/)).toBeInTheDocument();
    expect(within(items[1]).getByText("Anulado: pieza equivocada")).toBeInTheDocument();
    expect(screen.getByText(/80\.00/, { selector: "span.font-mono.font-semibold" })).toBeInTheDocument();
  });

  it("sin capacidad clínica muestra el acceso denegado con el motivo y no pide la lista", async () => {
    let asked = false;
    server.use(
      ...credentialHandlers({ current: WITHOUT_CREDENTIAL }).handlers,
      http.get("*/patients/1/treatments", () => {
        asked = true;
        return HttpResponse.json({ items: [], totalRegistered: 0, enabledForTreatment: true });
      }),
    );
    renderScreen();

    expect(await screen.findByText("Sin acceso a los tratamientos")).toBeInTheDocument();
    expect(screen.getByText("Para ver los tratamientos, declara tu credencial profesional.")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Declarar credencial" })).toBeInTheDocument();
    expect(screen.queryByRole("list", { name: "Tratamientos realizados" })).not.toBeInTheDocument();
    expect(asked).toBe(false);
  });

  it("si el servidor responde 403, manda el servidor: acceso denegado, no lista vacía", async () => {
    server.use(
      http.get("*/patients/1/treatments", () =>
        HttpResponse.json(
          { status: 403, type: "/errors/clinical-capacity-required", reason: "REVOKED", detail: "x" },
          { status: 403 },
        )),
    );
    renderScreen();

    expect(await screen.findByText("Sin acceso a los tratamientos")).toBeInTheDocument();
    expect(screen.getByText(/retiró tu capacidad clínica/)).toBeInTheDocument();
    expect(screen.queryByText("Sin tratamientos registrados")).not.toBeInTheDocument();
  });

  it("con la Historia Clínica sin sellar, Registrar queda deshabilitado con el motivo", async () => {
    server.use(
      http.get("*/patients/1/treatments", () =>
        HttpResponse.json({ items: [], totalRegistered: 0, enabledForTreatment: false })),
    );
    renderScreen();

    expect(await screen.findByText("Primero debe sellarse la Historia Clínica del paciente.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Registrar tratamiento" })).toBeDisabled();
  });

  it("con el tarifario vacío, Registrar queda deshabilitado y lleva al tarifario", async () => {
    server.use(http.get("*/procedures", () => HttpResponse.json([])));
    renderScreen();

    expect(await screen.findByText(/El tarifario no tiene procedimientos activos/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Registrar tratamiento" })).toBeDisabled();
  });

  it("registra con el precio precargado y ajustable", async () => {
    const { user, dialog } = await openRegister();

    await user.selectOptions(within(dialog).getByLabelText(/Procedimiento/), "1");
    const price = within(dialog).getByLabelText(/Importe/);
    await waitFor(() => expect(price).toHaveValue("80.00"));
    await user.clear(price);
    await user.type(price, "60");
    await user.click(within(dialog).getByRole("button", { name: "Registrar" }));

    await waitFor(() =>
      expect(registeredBody).toEqual({
        procedureId: 1,
        performedOn: clinicToday(),
        location: { kind: "GENERAL", teeth: [], surfaces: [] },
        price: 60,
      }),
    );
  });

  it("solo ofrece las superficies que aplican a la pieza", async () => {
    const { user, dialog } = await openRegister();

    await user.selectOptions(within(dialog).getByLabelText(/Ubicación/), "TOOTH");
    await user.type(within(dialog).getByLabelText(/Pieza \(FDI\)/), "11");

    expect(await within(dialog).findByLabelText("Incisal")).toBeInTheDocument();
    expect(within(dialog).queryByLabelText("Oclusal")).not.toBeInTheDocument();
  });

  it("bloquea un rango de una sola pieza sin llamar al servidor", async () => {
    const { user, dialog } = await openRegister();

    await user.selectOptions(within(dialog).getByLabelText(/Procedimiento/), "1");
    await user.selectOptions(within(dialog).getByLabelText(/Ubicación/), "TOOTH_RANGE");
    await user.type(within(dialog).getByLabelText(/Piezas del rango/), "14");
    await user.click(within(dialog).getByRole("button", { name: "Registrar" }));

    expect(await within(dialog).findByText("Un rango lleva al menos dos piezas")).toBeInTheDocument();
    expect(registeredBody).toBeNull();
  });

  it("muestra el rechazo del servidor por Historia no sellada en el diálogo", async () => {
    server.use(
      http.post("*/patients/1/treatments", () =>
        HttpResponse.json(
          {
            status: 409,
            type: "/errors/clinical-history-not-completed",
            detail: "Primero debe completarse la Historia Clínica del paciente.",
          },
          { status: 409 },
        )),
    );
    const { user, dialog } = await openRegister();

    await user.selectOptions(within(dialog).getByLabelText(/Procedimiento/), "1");
    await user.click(within(dialog).getByRole("button", { name: "Registrar" }));

    expect(await within(dialog).findByRole("alert")).toHaveTextContent(
      "Primero debe completarse la Historia Clínica del paciente.",
    );
  });

  it("anular pide motivo y solo aparece para quien lo registró", async () => {
    const user = userEvent.setup();
    renderScreen();
    const list = await screen.findByRole("list", { name: "Tratamientos realizados" });
    const [registered, annulled] = within(list).getAllByRole("listitem");
    expect(within(annulled).queryByRole("button", { name: "Anular" })).not.toBeInTheDocument();

    await user.click(within(registered).getByRole("button", { name: "Anular" }));
    const dialog = await screen.findByRole("dialog");
    await user.click(within(dialog).getByRole("button", { name: "Anular" }));
    expect(await within(dialog).findByText("El motivo es obligatorio")).toBeInTheDocument();
    expect(annulBody).toBeNull();

    await user.type(within(dialog).getByLabelText(/Motivo/), "pieza equivocada");
    await user.click(within(dialog).getByRole("button", { name: "Anular" }));
    await waitFor(() => expect(annulBody).toEqual({ reason: "pieza equivocada" }));
  });

  it("otro usuario no ve la acción de anular", async () => {
    useSessionStore.getState().setSession("token", { id: 8, email: "otro@test.local" } as never);
    renderScreen();

    const list = await screen.findByRole("list", { name: "Tratamientos realizados" });
    expect(within(list).queryByRole("button", { name: "Anular" })).not.toBeInTheDocument();
  });
});
