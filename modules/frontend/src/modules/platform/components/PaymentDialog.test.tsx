import { afterEach, describe, expect, it, vi } from "vitest";
import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { renderConsole } from "../test/renderConsole";
import { CLINICS, PLANS, SONRISA_DETAIL, period } from "../test/platformFixtures";

type Sent = { requestId: string; amount: number; months: number; operationNumber: string };

function handlers(reply: (body: Sent, call: number) => Response) {
  const sent: Sent[] = [];
  return {
    sent,
    list: [
      http.get("*/platform/organizations", () => HttpResponse.json(CLINICS)),
      http.get("*/platform/plans", () => HttpResponse.json(PLANS)),
      http.get("*/platform/organizations/7/subscription", () => HttpResponse.json(SONRISA_DETAIL)),
      http.post("*/platform/organizations/7/subscription/payments", async ({ request }) => {
        const body = (await request.json()) as Sent;
        sent.push(body);
        return reply(body, sent.length);
      }),
    ],
  };
}

const ok = () =>
  HttpResponse.json(period({ id: 40, coversFrom: "2026-12-29", coversUntil: "2027-01-28" }), { status: 201 });

async function openPayment(user: ReturnType<typeof userEvent.setup>) {
  await user.click(await screen.findByRole("button", { name: "Registrar pago" }));
  return screen.findByRole("dialog");
}

async function fill(user: ReturnType<typeof userEvent.setup>, dialog: HTMLElement, operation = "00456789") {
  await user.type(within(dialog).getByLabelText(/n\.º de operación/i), operation);
}

afterEach(() => vi.useRealTimers());

describe("Registrar un pago desde el detalle (add-platform-console)", () => {
  it("confirma repitiendo clínica, slug, monto, meses y operación, y muestra qué fechas cubrió", async () => {
    const user = userEvent.setup();
    const api = handlers(ok);
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openPayment(user);
    expect(within(dialog).getByLabelText(/monto total/i)).toHaveValue("120.00"); // precio de lista × 1 mes
    await fill(user, dialog);
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));

    expect(dialog).toHaveTextContent("Sonrisa Norte");
    expect(dialog).toHaveTextContent("sonrisa-norte");
    expect(dialog).toHaveTextContent(/S\/\s?120\.00/);
    expect(dialog).toHaveTextContent("00456789");
    await user.click(within(dialog).getByRole("button", { name: "Registrar pago" }));

    expect(await within(dialog).findByText("Pago registrado")).toBeInTheDocument();
    expect(within(dialog).getByRole("status")).toHaveTextContent(/29 dic\.? 2026.*28 ene\.? 2027/);
    expect(api.sent).toHaveLength(1);
    expect(api.sent[0]).toMatchObject({ amount: 120, months: 1, operationNumber: "00456789", planCode: "BASIC" });
  });

  it("cancelar la confirmación no registra nada y el formulario conserva los datos", async () => {
    const user = userEvent.setup();
    const api = handlers(ok);
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openPayment(user);
    await fill(user, dialog);
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));
    await user.click(within(dialog).getByRole("button", { name: "Volver y corregir" }));

    expect(within(dialog).getByLabelText(/n\.º de operación/i)).toHaveValue("00456789");
    expect(api.sent).toHaveLength(0);
  });

  it("marca los campos inválidos antes de enviar", async () => {
    const user = userEvent.setup();
    const api = handlers(ok);
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openPayment(user);
    const amount = within(dialog).getByLabelText(/monto total/i);
    await user.clear(amount);
    await user.type(amount, "0");
    const months = within(dialog).getByLabelText(/meses/i);
    await user.clear(months);
    await user.type(months, "25");
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));

    expect(await within(dialog).findByText("Debe ser mayor que cero")).toBeInTheDocument();
    expect(within(dialog).getByText("Entre 1 y 24 meses")).toBeInTheDocument();
    expect(within(dialog).getByText("El número de operación es obligatorio")).toBeInTheDocument();
    expect(api.sent).toHaveLength(0);
  });

  it("un error de validación de la API se muestra en su campo", async () => {
    const user = userEvent.setup();
    const api = handlers(() =>
      HttpResponse.json(
        { status: 400, errors: [{ field: "operationNumber", message: "Ese número no es válido" }] },
        { status: 400 },
      ),
    );
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openPayment(user);
    await fill(user, dialog);
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));
    await user.click(within(dialog).getByRole("button", { name: "Registrar pago" }));

    expect(await within(dialog).findByText("Ese número no es válido")).toBeInTheDocument();
  });

  it("la fecha de la transferencia se compara con el día de Perú, no el del navegador", async () => {
    // 4 ene 2027, 22:30 en Lima = 5 ene 03:30 UTC: el 5 de enero todavía es futuro en Perú.
    vi.useFakeTimers({ shouldAdvanceTime: true, now: new Date("2027-01-05T03:30:00Z") });
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    const api = handlers(ok);
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openPayment(user);
    const date = within(dialog).getByLabelText(/fecha de la transferencia/i);
    expect(date).toHaveValue("2027-01-04");
    await user.clear(date);
    await user.type(date, "2027-01-05");
    await fill(user, dialog);
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));

    expect(await within(dialog).findByText("La transferencia no puede ser posterior a hoy")).toBeInTheDocument();
  });
});

describe("Un reintento desde la consola no duplica el registro (add-platform-console)", () => {
  it("tras un fallo de red, reintentar con los mismos datos reenvía el mismo identificador", async () => {
    const user = userEvent.setup();
    const api = handlers((_, call) => (call === 1 ? HttpResponse.error() : ok()));
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openPayment(user);
    await fill(user, dialog);
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));
    await user.click(within(dialog).getByRole("button", { name: "Registrar pago" }));
    await user.click(await within(dialog).findByRole("button", { name: "Reintentar" }));

    expect(await within(dialog).findByText("Pago registrado")).toBeInTheDocument();
    expect(api.sent).toHaveLength(2);
    expect(api.sent[1].requestId).toBe(api.sent[0].requestId);
  });

  it("un segundo pago real lleva un identificador nuevo", async () => {
    const user = userEvent.setup();
    const api = handlers(ok);
    renderConsole("/platform/clinics/7", { handlers: api.list });

    for (const operation of ["00000001", "00000002"]) {
      const dialog = await openPayment(user);
      await fill(user, dialog, operation);
      await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));
      await user.click(within(dialog).getByRole("button", { name: "Registrar pago" }));
      await user.click(await within(dialog).findByRole("button", { name: "Listo" }));
      await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    }

    expect(api.sent).toHaveLength(2);
    expect(api.sent[1].requestId).not.toBe(api.sent[0].requestId);
  });

  it("si se corrige un dato después de un fallo, va un identificador nuevo", async () => {
    const user = userEvent.setup();
    const api = handlers((_, call) => (call === 1 ? HttpResponse.error() : ok()));
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openPayment(user);
    await fill(user, dialog, "00000001");
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));
    await user.click(within(dialog).getByRole("button", { name: "Registrar pago" }));
    await user.click(await within(dialog).findByRole("button", { name: "Volver y corregir" }));
    const operation = within(dialog).getByLabelText(/n\.º de operación/i);
    await user.clear(operation);
    await user.type(operation, "00000009");
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));
    await user.click(within(dialog).getByRole("button", { name: "Registrar pago" }));

    expect(await within(dialog).findByText("Pago registrado")).toBeInTheDocument();
    expect(api.sent[1].operationNumber).toBe("00000009");
    expect(api.sent[1].requestId).not.toBe(api.sent[0].requestId);
  });

  it("si la API dice que el identificador ya se usó con otros datos, lo explica y el siguiente intento lleva uno nuevo", async () => {
    const user = userEvent.setup();
    const api = handlers((_, call) =>
      call === 1
        ? HttpResponse.json({ status: 409, type: "/errors/subscription-request-reused", detail: "x" }, { status: 409 })
        : ok(),
    );
    renderConsole("/platform/clinics/7", { handlers: api.list });

    const dialog = await openPayment(user);
    await fill(user, dialog);
    await user.click(within(dialog).getByRole("button", { name: "Revisar pago" }));
    await user.click(within(dialog).getByRole("button", { name: "Registrar pago" }));

    expect(await within(dialog).findByRole("alert")).toHaveTextContent("ya se usó con otros datos");
    expect(dialog).toHaveTextContent("00456789"); // la confirmación conserva los datos
    await user.click(within(dialog).getByRole("button", { name: "Reintentar" }));

    expect(await within(dialog).findByText("Pago registrado")).toBeInTheDocument();
    expect(api.sent[1].requestId).not.toBe(api.sent[0].requestId);
  });
});
