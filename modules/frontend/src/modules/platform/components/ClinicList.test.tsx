import { describe, expect, it } from "vitest";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { renderConsole } from "../test/renderConsole";
import { CLINICS, status } from "../test/platformFixtures";

const clinicsHandler = http.get("*/platform/organizations", () => HttpResponse.json(CLINICS));
const names = () =>
  within(screen.getByRole("list", { name: "Clínicas" }))
    .getAllByRole("link")
    .map((link) => link.querySelector("span span")?.textContent);

describe("Lista de clínicas (add-platform-console)", () => {
  it("muestra las clínicas en el orden del servidor, de la que vence antes, con estado y último día cubierto", async () => {
    renderConsole("/platform/clinics", { handlers: [clinicsHandler] });

    await screen.findByRole("list", { name: "Clínicas" });
    expect(names()).toEqual(["Dental Lima Sur", "Sonrisa Norte", "Diente Roto"]);
    const grace = screen.getByRole("link", { name: /Sonrisa Norte/ });
    expect(grace).toHaveTextContent("Vencida");
    expect(grace).toHaveTextContent(/28 dic\.? 2026/);
    expect(grace).toHaveTextContent("Vencida hace 7 días");
    expect(grace).toHaveAttribute("href", "/platform/clinics/7");
  });

  it("filtra por parte del nombre o del slug, sin tildes, sin perder el orden", async () => {
    const user = userEvent.setup();
    renderConsole("/platform/clinics", { handlers: [clinicsHandler] });

    await user.type(await screen.findByRole("searchbox", { name: "Buscar clínica" }), "SONRISA");
    expect(names()).toEqual(["Sonrisa Norte"]);

    await user.clear(screen.getByRole("searchbox", { name: "Buscar clínica" }));
    await user.type(screen.getByRole("searchbox", { name: "Buscar clínica" }), "-r");
    expect(names()).toEqual(["Diente Roto"]);
  });

  it("sin coincidencias lo dice y ofrece limpiar la búsqueda", async () => {
    const user = userEvent.setup();
    renderConsole("/platform/clinics", { handlers: [clinicsHandler] });

    await user.type(await screen.findByRole("searchbox", { name: "Buscar clínica" }), "xyz");
    expect(screen.getByText("Ninguna clínica coincide")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Limpiar búsqueda" }));
    expect(names()).toHaveLength(3);
  });

  it("si la lista no carga, muestra el error y permite reintentar", async () => {
    const user = userEvent.setup();
    let calls = 0;
    renderConsole("/platform/clinics", {
      handlers: [
        http.get("*/platform/organizations", () => {
          calls += 1;
          return calls === 1 ? new HttpResponse(null, { status: 500 }) : HttpResponse.json(CLINICS);
        }),
      ],
    });

    await user.click(await screen.findByRole("button", { name: "Reintentar" }));
    expect(await screen.findByRole("list", { name: "Clínicas" })).toBeInTheDocument();
  });
});

describe("Alta de clínica desde la consola (add-platform-console)", () => {
  const openDialog = async (user: ReturnType<typeof userEvent.setup>) => {
    await user.click(await screen.findByRole("button", { name: "Nueva clínica" }));
    return screen.findByRole("dialog");
  };

  it("da de alta la clínica, muestra la invitación y la clínica aparece en la lista en prueba", async () => {
    const user = userEvent.setup();
    let created = false;
    let sent: unknown;
    renderConsole("/platform/clinics", {
      handlers: [
        http.get("*/platform/organizations", () =>
          HttpResponse.json(
            created
              ? [...CLINICS, { organizationId: 9, name: "Clínica Sonrisas", slug: "clinica-sonrisas", status: status({ state: "TRIAL" }) }]
              : CLINICS,
          ),
        ),
        http.post("*/platform/organizations", async ({ request }) => {
          sent = await request.json();
          created = true;
          return HttpResponse.json(
            {
              organizationId: 9,
              name: "Clínica Sonrisas",
              slug: "clinica-sonrisas",
              adminEmail: "ana@sonrisas.pe",
              invitationExpiresAt: "2027-01-11T15:00:00Z",
            },
            { status: 201 },
          );
        }),
      ],
    });

    const dialog = await openDialog(user);
    await user.type(within(dialog).getByLabelText(/nombre de la clínica/i), "Clínica Sonrisas");
    await user.type(within(dialog).getByLabelText(/correo del administrador/i), "ana@sonrisas.pe");
    await user.click(within(dialog).getByRole("button", { name: "Dar de alta" }));

    expect(await within(dialog).findByText("Clínica dada de alta")).toBeInTheDocument();
    expect(dialog).toHaveTextContent("ana@sonrisas.pe");
    expect(dialog).toHaveTextContent(/11 ene\.? 2027/);
    expect(sent).toEqual({ organizationName: "Clínica Sonrisas", adminEmail: "ana@sonrisas.pe" });
    await user.click(within(dialog).getByRole("button", { name: "Listo" }));
    expect(await screen.findByRole("link", { name: /Clínica Sonrisas/ })).toHaveTextContent("En prueba");
  });

  it("con datos inválidos marca el campo y no da de alta nada", async () => {
    const user = userEvent.setup();
    let posted = false;
    renderConsole("/platform/clinics", {
      handlers: [
        clinicsHandler,
        http.post("*/platform/organizations", () => {
          posted = true;
          return new HttpResponse(null, { status: 201 });
        }),
      ],
    });

    const dialog = await openDialog(user);
    await user.type(within(dialog).getByLabelText(/nombre de la clínica/i), "C");
    await user.type(within(dialog).getByLabelText(/correo del administrador/i), "no-es-correo");
    await user.click(within(dialog).getByRole("button", { name: "Dar de alta" }));

    expect(await within(dialog).findByText("El nombre debe tener al menos 2 caracteres")).toBeInTheDocument();
    expect(within(dialog).getByText("Correo electrónico no válido")).toBeInTheDocument();
    expect(posted).toBe(false);
  });

  it("si la API rechaza un campo, lo muestra junto a él y conserva los datos", async () => {
    const user = userEvent.setup();
    renderConsole("/platform/clinics", {
      handlers: [
        clinicsHandler,
        http.post("*/platform/organizations", () =>
          HttpResponse.json(
            { status: 400, errors: [{ field: "adminEmail", message: "Ese correo ya tiene una invitación pendiente" }] },
            { status: 400 },
          ),
        ),
      ],
    });

    const dialog = await openDialog(user);
    await user.type(within(dialog).getByLabelText(/nombre de la clínica/i), "Clínica Sonrisas");
    await user.type(within(dialog).getByLabelText(/correo del administrador/i), "ana@sonrisas.pe");
    await user.click(within(dialog).getByRole("button", { name: "Dar de alta" }));

    expect(await within(dialog).findByText("Ese correo ya tiene una invitación pendiente")).toBeInTheDocument();
    expect(within(dialog).getByLabelText(/nombre de la clínica/i)).toHaveValue("Clínica Sonrisas");
    expect(screen.queryByRole("link", { name: /Clínica Sonrisas/ })).not.toBeInTheDocument();
  });
});
