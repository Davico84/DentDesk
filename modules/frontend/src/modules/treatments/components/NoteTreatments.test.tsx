import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { renderWithProviders } from "@/test/utils";
import { server } from "@/test/mocks/server";
import { useSessionStore } from "@/store/useSessionStore";
import { credentialHandlers, ENABLED, WITHOUT_CREDENTIAL } from "@/modules/staff/test/credentialApiMocks";
import { NoteTreatments } from "./NoteTreatments";

// "Tratamientos de esta atención" en la nota de consulta (add-treatments 5.5).
const SIGNER = { fullName: "Dra. Ríos", copNumber: "12345", licensedUntil: "2027-12-31" };
const OF_NOTE = {
  id: 100,
  patientId: 1,
  procedureId: 1,
  procedureName: "Profilaxis",
  price: 50,
  performedOn: "2026-11-20",
  locationKind: "GENERAL",
  teeth: [],
  surfaces: [],
  consultationNoteId: 10,
  signedByUserId: 7,
  signer: SIGNER,
  registeredAt: "2026-11-20T15:00:00Z",
  status: "REGISTRADO",
};

let listedNote: string | null;
let registeredBody: Record<string, unknown> | null;

beforeEach(() => {
  listedNote = null;
  registeredBody = null;
  useSessionStore.getState().setSession("token", { id: 7, email: "autor@test.local" } as never);
  server.use(
    ...credentialHandlers({ current: ENABLED }).handlers,
    http.get("*/procedures", () => HttpResponse.json([{ id: 1, name: "Profilaxis", price: 50, active: true }])),
    http.get("*/patients/1/treatments", ({ request }) => {
      listedNote = new URL(request.url).searchParams.get("consultationNoteId");
      return HttpResponse.json({ items: [OF_NOTE], totalRegistered: 50, enabledForTreatment: true });
    }),
    http.post("*/patients/1/treatments", async ({ request }) => {
      registeredBody = (await request.json()) as Record<string, unknown>;
      return HttpResponse.json(OF_NOTE, { status: 201 });
    }),
  );
});

afterEach(() => useSessionStore.getState().clear());

describe("NoteTreatments", () => {
  it("lista solo los tratamientos de la nota", async () => {
    renderWithProviders(<NoteTreatments patientId={1} noteId={10} />);

    const list = await screen.findByRole("list", { name: "Tratamientos realizados" });
    expect(within(list).getByText("Profilaxis")).toBeInTheDocument();
    expect(listedNote).toBe("10");
  });

  it("registrar desde la nota envía su id", async () => {
    const user = userEvent.setup();
    renderWithProviders(<NoteTreatments patientId={1} noteId={10} />);
    await screen.findByRole("list", { name: "Tratamientos realizados" });

    await user.click(screen.getByRole("button", { name: "Registrar tratamiento" }));
    const dialog = await screen.findByRole("dialog");
    await user.selectOptions(within(dialog).getByLabelText(/Procedimiento/), "1");
    await user.click(within(dialog).getByRole("button", { name: "Registrar" }));

    await waitFor(() => expect(registeredBody).toMatchObject({ procedureId: 1, consultationNoteId: 10 }));
  });

  it("sin capacidad clínica la sección no aparece", async () => {
    server.use(...credentialHandlers({ current: WITHOUT_CREDENTIAL }).handlers);
    renderWithProviders(<NoteTreatments patientId={1} noteId={10} />);

    await waitFor(() => expect(listedNote).toBeNull());
    expect(screen.queryByText("Tratamientos de esta atención")).not.toBeInTheDocument();
  });
});
