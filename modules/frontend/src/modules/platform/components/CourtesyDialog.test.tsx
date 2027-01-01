import { describe, expect, it } from "vitest";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { renderConsole } from "../test/renderConsole";
import { CLINICS, PLANS, SONRISA_DETAIL, period } from "../test/platformFixtures";

function handlers(reply: () => Response) {
  const sent: unknown[] = [];
  return {
    sent,
    list: [
      http.get("*/platform/organizations", () => HttpResponse.json(CLINICS)),
      http.get("*/platform/plans", () => HttpResponse.json(PLANS)),
      http.get("*/platform/organizations/7/subscription", () => HttpResponse.json(SONRISA_DETAIL)),
      http.post("*/platform/organizations/7/subscription/courtesies", async ({ request }) => {
        sent.push(await request.json());
        return reply();
      }),
    ],
  };
}

async function openCourtesy(user: ReturnType<typeof userEvent.setup>) {
  await user.click(await screen.findByRole("button", { name: "Dar cortesía" }));
  return screen.findByRole("dialog");
}

describe("Dar días de cortesía (add-platform-console)", () => {
  it("con 15 días y un motivo, confirma y muestra las fechas que cubre", async () => {
    const user = userEvent.setup();
    const api = handlers(() =>
      HttpResponse.json(
        period({ id: 41, kind: "COURTESY", coversFrom: "2026-12-29", coversUntil: "2027-01-12", amount: undefined }),
        { status: 201 },
      ),
    );
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openCourtesy(user);
    await user.type(within(dialog).getByLabelText(/motivo/i), "Extensión de la prueba");
    await user.click(within(dialog).getByRole("button", { name: "Revisar cortesía" }));
    expect(dialog).toHaveTextContent("¿Dar 15 días de cortesía?");
    await user.click(within(dialog).getByRole("button", { name: "Dar cortesía" }));

    expect(await within(dialog).findByText("Cortesía registrada")).toBeInTheDocument();
    expect(within(dialog).getByRole("status")).toHaveTextContent(/29 dic\.? 2026.*12 ene\.? 2027/);
    expect(api.sent).toEqual([expect.objectContaining({ days: 15, reason: "Extensión de la prueba" })]);
  });

  it("días fuera de 1 a 365 o sin motivo se marcan y no se registra nada", async () => {
    const user = userEvent.setup();
    const api = handlers(() => new HttpResponse(null, { status: 201 }));
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openCourtesy(user);
    const days = within(dialog).getByLabelText(/días/i);
    await user.clear(days);
    await user.type(days, "400");
    await user.click(within(dialog).getByRole("button", { name: "Revisar cortesía" }));

    expect(await within(dialog).findByText("Entre 1 y 365 días")).toBeInTheDocument();
    expect(within(dialog).getByText("El motivo es obligatorio")).toBeInTheDocument();
    expect(api.sent).toHaveLength(0);
  });

  it("si la API rechaza un campo, lo muestra en él y conserva los datos", async () => {
    const user = userEvent.setup();
    const api = handlers(() =>
      HttpResponse.json(
        { status: 400, errors: [{ field: "reason", message: "El motivo es demasiado largo" }] },
        { status: 400 },
      ),
    );
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openCourtesy(user);
    await user.type(within(dialog).getByLabelText(/motivo/i), "Extensión");
    await user.click(within(dialog).getByRole("button", { name: "Revisar cortesía" }));
    await user.click(within(dialog).getByRole("button", { name: "Dar cortesía" }));

    expect(await within(dialog).findByText("El motivo es demasiado largo")).toBeInTheDocument();
    expect(within(dialog).getByLabelText(/motivo/i)).toHaveValue("Extensión");
  });
});
