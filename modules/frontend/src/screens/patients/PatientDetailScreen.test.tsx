import { beforeEach, describe, it, expect, vi } from "vitest";
import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { toast } from "sonner";
import { Routes, Route } from "react-router-dom";
import { http, HttpResponse } from "msw";
import { renderWithProviders } from "@/test/utils";
import { server } from "@/test/mocks/server";
import { rememberPatientsList } from "@/modules/patients/utils/listNavigation";
import { PatientDetailScreen } from "./PatientDetailScreen";

vi.mock("sonner", () => ({ toast: { success: vi.fn(), warning: vi.fn(), error: vi.fn() } }));

const BASE_PATIENT = {
  id: 1,
  fullName: "Ada Lovelace",
  birthDate: "1990-01-01",
  minor: false,
  phone: "+51987654321",
  status: "ACTIVE" as const,
};

function renderDetail(patient: Record<string, unknown>) {
  server.use(http.get("*/patients/1", () => HttpResponse.json(patient)));
  return renderWithProviders(
    <Routes>
      <Route path="/patients/:id" element={<PatientDetailScreen />} />
    </Routes>,
    { initialEntries: ["/patients/1"] },
  );
}

/**
 * update-patients D1: el aviso de teléfono compartido es no bloqueante — se muestra como
 * información persistente en la ficha, no como un error.
 */
describe("PatientDetailScreen — aviso de teléfono compartido", () => {
  it("muestra el aviso cuando el teléfono está compartido con otros pacientes", async () => {
    renderDetail({ ...BASE_PATIENT, phoneSharedWithOtherPatients: true });

    expect(
      await screen.findByText(/este teléfono también está registrado a nombre de otro paciente/i),
    ).toBeInTheDocument();
  });

  it("no muestra el aviso cuando el teléfono no está compartido", async () => {
    renderDetail({ ...BASE_PATIENT, phoneSharedWithOtherPatients: false });

    expect(await screen.findByText("Ada Lovelace")).toBeInTheDocument();
    expect(
      screen.queryByText(/este teléfono también está registrado a nombre de otro paciente/i),
    ).not.toBeInTheDocument();
  });
});

// update-patient-detail-layout: accesos, acciones y datos de la ficha (revierte la ubicación de add-patient-billing D8).

const MODULES = [
  ["Historia Clínica", "/patients/1/clinical-history"],
  ["Consultas", "/patients/1/consultations"],
  ["Odontograma", "/patients/1/dental-chart"],
  ["Plan", "/patients/1/treatment-plan"],
  ["Tratamientos", "/patients/1/treatments"],
  ["Cuenta", "/patients/1/account"],
] as const;

/** Ficha cuyo estado cambia con la baja, como el servidor: tras un POST exitoso, la siguiente lectura llega de baja. */
function renderMutable(initial: Record<string, unknown>, deactivateResponse: () => Response = () => new HttpResponse(null, { status: 204 })) {
  let current = { ...initial };
  const deactivateCalls: number[] = [];
  server.use(
    http.get("*/patients/1", () => HttpResponse.json(current)),
    http.post("*/patients/1/deactivate", () => {
      deactivateCalls.push(1);
      const response = deactivateResponse();
      if (response.status < 400 && response.type !== "error") current = { ...current, status: "INACTIVE" };
      return response;
    }),
  );
  const view = renderWithProviders(
    <Routes>
      <Route path="/patients/:id" element={<PatientDetailScreen />} />
    </Routes>,
    { initialEntries: ["/patients/1"] },
  );
  return { ...view, deactivateCalls };
}

describe("PatientDetailScreen — módulos y migas", () => {
  beforeEach(() => sessionStorage.clear());

  it("muestra los seis módulos en orden dentro de «Módulos del paciente», cada uno con su enlace", async () => {
    renderDetail(BASE_PATIENT);

    const nav = await screen.findByRole("navigation", { name: "Módulos del paciente" });
    const links = within(nav).getAllByRole("link");
    expect(links.map((link) => link.textContent)).toEqual(MODULES.map(([label]) => label));
    for (const [label, href] of MODULES) {
      const link = within(nav).getByRole("link", { name: label });
      expect(link).toHaveAttribute("href", href);
      // Cada módulo lleva su ícono, decorativo: el nombre ya lo dice.
      expect(link.querySelector("svg")).toHaveAttribute("aria-hidden", "true");
    }
  });

  it("las migas vuelven al listado filtrado guardado y marcan la ficha como página actual", async () => {
    rememberPatientsList("/patients?q=Ada&pagina=2&inactivos=1");
    renderDetail(BASE_PATIENT);

    const crumbs = await screen.findByRole("navigation", { name: "Ubicación" });
    expect(within(crumbs).getByRole("link", { name: "Pacientes" })).toHaveAttribute(
      "href",
      "/patients?q=Ada&pagina=2&inactivos=1",
    );
    expect(within(crumbs).getByText("Ficha del paciente")).toHaveAttribute("aria-current", "page");
  });
});

describe("PatientDetailScreen — acciones", () => {
  beforeEach(() => vi.mocked(toast.error).mockClear());

  it("un paciente activo muestra Editar y Dar de baja, sin Reactivar", async () => {
    renderDetail(BASE_PATIENT);

    expect(await screen.findByRole("link", { name: "Editar" })).toHaveAttribute("href", "/patients/1/edit");
    expect(screen.getByRole("button", { name: "Dar de baja" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Reactivar" })).not.toBeInTheDocument();
  });

  it("cancelar la baja, con el botón o con Escape, no llama a la API y devuelve el foco a «Dar de baja»", async () => {
    const user = userEvent.setup();
    const { deactivateCalls } = renderMutable(BASE_PATIENT);
    const trigger = await screen.findByRole("button", { name: "Dar de baja" });

    await user.click(trigger);
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Cancelar" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(trigger).toHaveFocus();
    expect(trigger).toBeEnabled();

    await user.click(trigger);
    await screen.findByRole("dialog");
    await user.keyboard("{Escape}");
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(trigger).toHaveFocus();
    expect(deactivateCalls).toHaveLength(0);
  });

  it.each([
    ["el servidor la rechaza", () => HttpResponse.json({ title: "Error" }, { status: 500 })],
    ["falla la conexión", () => HttpResponse.error()],
  ])("si %s, avisa, deja la confirmación abierta y habilitada, y la ficha sigue activa", async (_case, failure) => {
    const user = userEvent.setup();
    renderMutable(BASE_PATIENT, failure);

    await user.click(await screen.findByRole("button", { name: "Dar de baja" }));
    const dialog = await screen.findByRole("dialog");
    await user.click(within(dialog).getByRole("button", { name: "Dar de baja" }));

    await waitFor(() => expect(toast.error).toHaveBeenCalledTimes(1));
    const [message] = vi.mocked(toast.error).mock.calls[0];
    expect(typeof message === "string" && message.trim().length > 0).toBe(true);
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    const confirm = within(dialog).getByRole("button", { name: "Dar de baja" });
    await waitFor(() => expect(confirm).toBeEnabled());
    expect(dialog).toContainElement(document.activeElement as HTMLElement);
    expect(screen.getByText("Activo")).toBeInTheDocument();
  });

  it("un paciente dado de baja muestra Editar y Reactivar, sin Dar de baja", async () => {
    renderDetail({ ...BASE_PATIENT, status: "INACTIVE" });

    expect(await screen.findByRole("button", { name: "Reactivar" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Editar" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Dar de baja" })).not.toBeInTheDocument();
  });

  it("si el servidor confirma la baja pero la ficha sigue activa, la siguiente cancelación devuelve el foco igual", async () => {
    const user = userEvent.setup();
    server.use(
      http.get("*/patients/1", () => HttpResponse.json(BASE_PATIENT)),
      http.post("*/patients/1/deactivate", () => new HttpResponse(null, { status: 204 })),
    );
    renderWithProviders(
      <Routes>
        <Route path="/patients/:id" element={<PatientDetailScreen />} />
      </Routes>,
      { initialEntries: ["/patients/1"] },
    );
    const trigger = await screen.findByRole("button", { name: "Dar de baja" });

    await user.click(trigger);
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Dar de baja" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());

    await user.click(trigger);
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Cancelar" }));
    await waitFor(() => expect(trigger).toHaveFocus());
  });

  it("tras confirmar la baja aparece Reactivar, con el foco en él", async () => {
    const user = userEvent.setup();
    renderMutable(BASE_PATIENT);

    await user.click(await screen.findByRole("button", { name: "Dar de baja" }));
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Dar de baja" }));

    const reactivate = await screen.findByRole("button", { name: "Reactivar" });
    await waitFor(() => expect(reactivate).toHaveFocus());
    expect(screen.queryByRole("button", { name: "Dar de baja" })).not.toBeInTheDocument();
  });
});

describe("PatientDetailScreen — datos", () => {
  const FULL = {
    ...BASE_PATIENT,
    birthDate: "2019-01-19",
    email: "",
    emergencyContactName: "Grace Hopper",
    emergencyContactRelationship: "Tía",
    emergencyContactPhone: "+51911111111",
    allergies: [],
  };

  it("muestra la fecha larga y «No registrado» en los datos vacíos, incluida una anamnesis vacía", async () => {
    renderDetail(FULL);

    expect(await screen.findByText("19 de enero de 2019")).toBeInTheDocument();
    const contact = screen.getByRole("heading", { name: "Contacto" }).closest("section")!;
    expect(within(contact).getByText("Correo").nextElementSibling).toHaveTextContent("No registrado");
    const anamnesis = screen.getByRole("heading", { name: "Anamnesis" }).closest("section")!;
    expect(within(anamnesis).getByText("Alergias").nextElementSibling).toHaveTextContent("No registrado");
  });

  it("sin fecha de nacimiento, se lee «No registrado» y no se muestra la edad", async () => {
    renderDetail({ ...BASE_PATIENT, birthDate: undefined });

    const personal = (await screen.findByRole("heading", { name: "Datos personales" })).closest("section")!;
    expect(within(personal).getByText("Fecha de nacimiento").nextElementSibling).toHaveTextContent("No registrado");
    expect(screen.queryByText(/años/)).not.toBeInTheDocument();
  });

  it("el contacto de emergencia va en el orden nombre, parentesco y teléfono", async () => {
    renderDetail(FULL);

    const emergency = (await screen.findByRole("heading", { name: "Contacto de emergencia" })).closest("section")!;
    const labels = within(emergency).getAllByRole("term").map((term) => term.textContent);
    expect(labels).toEqual(["Nombre", "Parentesco", "Teléfono"]);
  });

  it("sin responsable no se muestra ese grupo; con responsable, sí", async () => {
    const { unmount } = renderDetail(FULL);
    expect(await screen.findByRole("heading", { name: "Contacto de emergencia" })).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Responsable" })).not.toBeInTheDocument();
    unmount();

    renderDetail({ ...FULL, guardianName: "Charles Babbage", guardianPhone: "+51922222222" });
    expect(await screen.findByRole("heading", { name: "Responsable" })).toBeInTheDocument();
  });

  it("la anamnesis congelada se marca de solo lectura y ofrece ir a las consultas", async () => {
    renderDetail({ ...FULL, anamnesisFrozen: true });

    const anamnesis = (await screen.findByRole("heading", { name: "Anamnesis al dar de alta" })).closest("section")!;
    expect(within(anamnesis).getByText("Solo lectura")).toBeInTheDocument();
    expect(within(anamnesis).getByRole("link", { name: "Ir a Consultas" })).toHaveAttribute(
      "href",
      "/patients/1/consultations",
    );
  });

  it("la anamnesis todavía editable no tiene la marca ni «Ir a Consultas»", async () => {
    renderDetail({ ...FULL, anamnesisFrozen: false });

    const anamnesis = (await screen.findByRole("heading", { name: "Anamnesis" })).closest("section")!;
    expect(within(anamnesis).queryByText("Solo lectura")).not.toBeInTheDocument();
    expect(within(anamnesis).queryByRole("link", { name: "Ir a Consultas" })).not.toBeInTheDocument();
  });
});
