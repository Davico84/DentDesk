import { beforeEach, describe, expect, it } from "vitest";
import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { renderWithProviders } from "@/test/utils";
import { server } from "@/test/mocks/server";
import { ProceduresSettingsScreen } from "./ProceduresSettingsScreen";

// Scenarios de "Tarifario de procedimientos administrado por el ADMIN" en la interfaz (add-treatments 4.2). Que un
// MEMBER no vea la sección lo cubre `sections.test.ts`.
type Procedure = { id: number; name: string; code?: string; price: number; active: boolean };

let procedures: Procedure[];
let lastBody: Record<string, unknown> | null;
let deactivated: boolean;

beforeEach(() => {
  procedures = [{ id: 1, name: "Obturación simple", code: "D2140", price: 80, active: true }];
  lastBody = null;
  deactivated = false;
  server.use(
    http.get("*/procedures", () => HttpResponse.json(procedures)),
    http.post("*/procedures", async ({ request }) => {
      lastBody = (await request.json()) as Record<string, unknown>;
      if (String(lastBody.name).toLowerCase() === "obturación simple") {
        return HttpResponse.json(
          { status: 409, type: "/errors/procedure-name-taken", detail: "Ya existe un procedimiento con ese nombre en el tarifario." },
          { status: 409 },
        );
      }
      if (String(lastBody.code ?? "").toLowerCase() === "d2140") {
        return HttpResponse.json(
          { status: 409, type: "/errors/procedure-code-taken", detail: "Ya existe un procedimiento con ese código en el tarifario." },
          { status: 409 },
        );
      }
      const created = { id: 2, active: true, ...(lastBody as object) } as Procedure;
      procedures = [...procedures, created];
      return HttpResponse.json(created, { status: 201 });
    }),
    http.post("*/procedures/1/deactivate", () => {
      deactivated = true;
      procedures = [{ ...procedures[0], active: false }];
      return HttpResponse.json(procedures[0]);
    }),
    http.post("*/procedures/1/reactivate", () => {
      procedures = [{ ...procedures[0], active: true }];
      return HttpResponse.json(procedures[0]);
    }),
    http.put("*/procedures/1", async ({ request }) => {
      lastBody = (await request.json()) as Record<string, unknown>;
      procedures = [{ id: 1, active: true, ...(lastBody as object) } as Procedure];
      return HttpResponse.json(procedures[0]);
    }),
  );
});

async function openAddDialog() {
  const user = userEvent.setup();
  renderWithProviders(<ProceduresSettingsScreen />);
  await screen.findByText("Obturación simple");
  await user.click(screen.getByRole("button", { name: "Agregar procedimiento" }));
  return { user, dialog: await screen.findByRole("dialog") };
}

describe("ProceduresSettingsScreen", () => {
  it("lista el tarifario con código y precio en soles", async () => {
    renderWithProviders(<ProceduresSettingsScreen />);

    const list = await screen.findByRole("list", { name: "Procedimientos del tarifario" });
    expect(within(list).getByText("Obturación simple")).toBeInTheDocument();
    expect(within(list).getByText("Código D2140")).toBeInTheDocument();
    expect(within(list).getByText("Activo")).toBeInTheDocument();
    expect(within(list).getByText(/80\.00/)).toBeInTheDocument();
  });

  it("agrega un procedimiento sin código", async () => {
    const { user, dialog } = await openAddDialog();

    await user.type(within(dialog).getByLabelText(/Nombre/), "Profilaxis");
    await user.type(within(dialog).getByLabelText(/Precio/), "50");
    await user.click(within(dialog).getByRole("button", { name: "Guardar" }));

    await waitFor(() => expect(lastBody).toEqual({ name: "Profilaxis", price: 50 }));
    expect(await screen.findByText("Profilaxis")).toBeInTheDocument();
  });

  it("edita el precio de un procedimiento", async () => {
    const user = userEvent.setup();
    renderWithProviders(<ProceduresSettingsScreen />);
    await user.click(await screen.findByRole("button", { name: "Acciones de Obturación simple" }));
    await user.click(await screen.findByRole("menuitem", { name: "Editar" }));
    const dialog = await screen.findByRole("dialog");
    const price = within(dialog).getByLabelText(/Precio/);

    expect(price).toHaveValue("80.00");
    await user.clear(price);
    await user.type(price, "95.50");
    await user.click(within(dialog).getByRole("button", { name: "Guardar" }));

    await waitFor(() => expect(lastBody).toMatchObject({ name: "Obturación simple", code: "D2140", price: 95.5 }));
  });

  it("muestra el nombre repetido en su campo", async () => {
    const { user, dialog } = await openAddDialog();

    await user.type(within(dialog).getByLabelText(/Nombre/), "obturación simple");
    await user.type(within(dialog).getByLabelText(/Precio/), "70");
    await user.click(within(dialog).getByRole("button", { name: "Guardar" }));

    expect(await within(dialog).findByText("Ya existe un procedimiento con ese nombre en el tarifario.")).toBeInTheDocument();
    expect(within(dialog).getByLabelText(/Nombre/)).toHaveAttribute("aria-invalid", "true");
  });

  it("muestra el código repetido en su campo", async () => {
    const { user, dialog } = await openAddDialog();

    await user.type(within(dialog).getByLabelText(/Nombre/), "Otra");
    await user.type(within(dialog).getByLabelText(/Código/), "d2140");
    await user.type(within(dialog).getByLabelText(/Precio/), "70");
    await user.click(within(dialog).getByRole("button", { name: "Guardar" }));

    expect(await within(dialog).findByText("Ya existe un procedimiento con ese código en el tarifario.")).toBeInTheDocument();
    expect(within(dialog).getByLabelText(/Código/)).toHaveAttribute("aria-invalid", "true");
  });

  it("bloquea un precio inválido en el formulario sin llamar al servidor", async () => {
    const { user, dialog } = await openAddDialog();

    await user.type(within(dialog).getByLabelText(/Nombre/), "Profilaxis");
    await user.type(within(dialog).getByLabelText(/Precio/), "10.555");
    await user.click(within(dialog).getByRole("button", { name: "Guardar" }));

    expect(await within(dialog).findByText(/hasta dos decimales/)).toBeInTheDocument();
    expect(lastBody).toBeNull();
  });
  it("desactivar pide confirmación; cancelar no cambia nada", async () => {
    const user = userEvent.setup();
    renderWithProviders(<ProceduresSettingsScreen />);
    await user.click(await screen.findByRole("button", { name: "Acciones de Obturación simple" }));
    await user.click(await screen.findByRole("menuitem", { name: "Desactivar" }));

    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText(/Los tratamientos ya registrados no cambian/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole("button", { name: "Cancelar" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(deactivated).toBe(false);
  });

  it("al confirmar, el procedimiento queda desactivado y se ofrece reactivarlo", async () => {
    const user = userEvent.setup();
    renderWithProviders(<ProceduresSettingsScreen />);
    await user.click(await screen.findByRole("button", { name: "Acciones de Obturación simple" }));
    await user.click(await screen.findByRole("menuitem", { name: "Desactivar" }));
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Desactivar" }));

    expect(await screen.findByText("Desactivado")).toBeInTheDocument();
    expect(deactivated).toBe(true);
    await user.click(screen.getByRole("button", { name: "Acciones de Obturación simple" }));
    expect(await screen.findByRole("menuitem", { name: "Reactivar" })).toBeInTheDocument();
  });
});
