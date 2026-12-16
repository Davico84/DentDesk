import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { Route, Routes } from "react-router-dom";
import { http, HttpResponse } from "msw";
import { renderWithProviders } from "@/test/utils";
import { server } from "@/test/mocks/server";
import { useSessionStore } from "@/store/useSessionStore";
import { PatientAccountScreen } from "./PatientAccountScreen";

// Scenarios de patient-billing en la interfaz: cuenta, registrar, anular y constancia (add-patient-billing 3 y 4).
const PATIENT = { id: 1, fullName: "Luis Paz", birthDate: "1990-05-10", phone: "+51 987 654 321", status: "ACTIVE" };

const CHARGE = {
  performedOn: "2026-12-10",
  procedureName: "Resina simple",
  procedureCode: "D2330",
  price: 190,
  dentistName: "Dra. Ríos",
  annulled: false,
};

const PAYMENT = {
  id: 7,
  amount: 150,
  method: "YAPE",
  reference: "8812",
  paidOn: "2026-12-11",
  registeredAt: "2026-12-11T15:00:00Z",
  registeredByName: "Ana Recepción",
  balanceAfter: 40,
  annullable: true,
};

const ANNULMENT = { reason: "monto equivocado", annulledByName: "Ana Recepción", annulledAt: "2026-12-11T16:30:00Z" };

let account: { balance: number; charges: object[]; payments: object[] };
let accountRequests: number;
let posted: { requestId: string }[];

beforeEach(() => {
  account = { balance: 40, charges: [CHARGE], payments: [PAYMENT] };
  accountRequests = 0;
  posted = [];
  useSessionStore.getState().setSession("token", { id: 3, organizationName: "Clínica Peñaflor" } as never);
  server.use(
    http.get("*/patients/1", () => HttpResponse.json(PATIENT)),
    http.get("*/patients/1/account", () => {
      accountRequests += 1;
      return HttpResponse.json(account);
    }),
    http.post("*/patients/1/payments", async ({ request }) => {
      posted.push((await request.json()) as { requestId: string });
      return HttpResponse.json({ ...PAYMENT, id: 8, amount: 40, balanceAfter: 0 }, { status: 201 });
    }),
  );
});

afterEach(() => {
  useSessionStore.getState().clear();
  vi.restoreAllMocks();
  Reflect.deleteProperty(navigator, "share");
  Reflect.deleteProperty(navigator, "canShare");
});

function renderScreen() {
  return renderWithProviders(
    <Routes>
      <Route path="/patients/:id/account" element={<PatientAccountScreen />} />
    </Routes>,
    { initialEntries: ["/patients/1/account"] },
  );
}

async function openRegister() {
  const user = userEvent.setup();
  renderScreen();
  await user.click(await screen.findByRole("button", { name: "Registrar pago" }));
  return { user, dialog: within(await screen.findByRole("dialog", { name: "Registrar pago" })) };
}

async function openReceipt() {
  const user = userEvent.setup();
  renderScreen();
  await user.click(await screen.findByRole("button", { name: /Constancia del pago/ }));
  const dialog = within(await screen.findByRole("dialog", { name: /Constancia de pago N°/ }));
  await dialog.findByRole("button", { name: "Descargar PDF" });
  return { user, dialog };
}

describe("Cuenta del paciente", () => {
  it("muestra el saldo y los movimientos del más reciente al más antiguo, cada uno con su tipo", async () => {
    renderScreen();
    const rows = within(await screen.findByRole("list", { name: "Movimientos de la cuenta" })).getAllByRole("listitem");
    expect(rows).toHaveLength(2);
    expect(rows[0]).toHaveTextContent(/Pago.*− S\/\s150\.00.*Yape · ref\. 8812.*11 dic.*Ana Recepción/);
    expect(rows[1]).toHaveTextContent(/Cargo.*S\/\s190\.00.*Resina simple.*D2330.*10 dic.*Dra\. Ríos/);
    expect(screen.getByRole("group", { name: "Saldo" })).toHaveTextContent(/Debe.*S\/\s40\.00/);
  });

  it.each([
    [-200, /A favor.*S\/\s200\.00/],
    [0, /Al día.*S\/\s0\.00/],
  ])("con saldo %s lo dice en palabras", async (balance, text) => {
    account.balance = balance;
    renderScreen();
    expect(await screen.findByRole("group", { name: "Saldo" })).toHaveTextContent(text);
  });

  it("lo anulado sigue visible y marcado; el pago, con motivo, quién y cuándo", async () => {
    account.charges = [{ ...CHARGE, annulled: true }];
    account.payments = [{ ...PAYMENT, annullable: false, annulment: ANNULMENT }];
    renderScreen();
    const rows = within(await screen.findByRole("list", { name: "Movimientos de la cuenta" })).getAllByRole("listitem");
    expect(rows[0]).toHaveTextContent(/Anulado: monto equivocado.*Ana Recepción.*11 dic.*11:30/);
    expect(rows[1]).toHaveTextContent("Anulado");
  });

  it("sin movimientos lo dice, y se puede registrar un pago", async () => {
    account = { balance: 0, charges: [], payments: [] };
    renderScreen();
    expect(await screen.findByText("Sin movimientos")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Registrar pago" })).toBeEnabled();
  });

  it("un paciente que no existe en la clínica no se encuentra; otro fallo se muestra como error", async () => {
    server.use(http.get("*/patients/1/account", () => HttpResponse.json({ status: 404 }, { status: 404 })));
    const { unmount } = renderScreen();
    expect(await screen.findByText("No encontramos este paciente")).toBeInTheDocument();
    unmount();

    server.use(http.get("*/patients/1/account", () => HttpResponse.json({ status: 500 }, { status: 500 })));
    renderScreen();
    expect(await screen.findByText("No pudimos cargar la cuenta")).toBeInTheDocument();
  });
});

describe("Registrar pago", () => {
  it("exige monto y medio, con el saldo a la vista", async () => {
    const { user, dialog } = await openRegister();
    expect(dialog.getByRole("group", { name: "Saldo" })).toHaveTextContent(/Debe.*40\.00/);
    await user.click(dialog.getByRole("button", { name: "Registrar pago" }));
    expect(await dialog.findByText("El monto es obligatorio")).toBeInTheDocument();
    expect(dialog.getByText("Elige el medio de pago")).toBeInTheDocument();
    expect(posted).toEqual([]);
  });

  it("registra el pago, refresca la cuenta y ofrece su constancia", async () => {
    const { user, dialog } = await openRegister();
    const before = accountRequests;
    await user.type(dialog.getByLabelText(/Monto/), "40");
    await user.selectOptions(dialog.getByLabelText(/Medio de pago/), "Yape");
    await user.click(dialog.getByRole("button", { name: "Registrar pago" }));

    expect(await screen.findByRole("dialog", { name: "Constancia de pago N° 000008" })).toBeInTheDocument();
    expect(posted).toEqual([{ amount: 40, method: "YAPE", requestId: expect.any(String) }]);
    await waitFor(() => expect(accountRequests).toBeGreaterThan(before));
  });

  it("avisa cuando el pago deja saldo a favor", async () => {
    const { user, dialog } = await openRegister();
    await user.type(dialog.getByLabelText(/Monto/), "40");
    expect(dialog.queryByRole("status")).not.toBeInTheDocument();
    await user.type(dialog.getByLabelText(/Monto/), ".50");
    expect(dialog.getByRole("status")).toHaveTextContent(/quedarán S\/\s0\.50 a favor/);
  });

  // Scenario: Reintento por una caída de red
  it("si la respuesta se pierde, el reintento lleva el mismo identificador; otra apertura, uno nuevo", async () => {
    server.use(
      http.post("*/patients/1/payments", async ({ request }) => {
        posted.push((await request.json()) as { requestId: string });
        return HttpResponse.error();
      }, { once: true }),
    );
    const { user, dialog } = await openRegister();
    await user.type(dialog.getByLabelText(/Monto/), "40");
    await user.selectOptions(dialog.getByLabelText(/Medio de pago/), "Efectivo");
    const before = accountRequests;
    await user.click(dialog.getByRole("button", { name: "Registrar pago" }));
    expect(await dialog.findByRole("alert")).toHaveTextContent("Inténtalo de nuevo");
    await waitFor(() => expect(accountRequests).toBeGreaterThan(before));

    await user.click(dialog.getByRole("button", { name: "Registrar pago" }));
    await screen.findByRole("dialog", { name: "Constancia de pago N° 000008" });
    expect(posted[1].requestId).toBe(posted[0].requestId);

    await user.keyboard("{Escape}");
    await user.click(await screen.findByRole("button", { name: "Registrar pago" }));
    const again = within(await screen.findByRole("dialog", { name: "Registrar pago" }));
    await user.type(again.getByLabelText(/Monto/), "40");
    await user.selectOptions(again.getByLabelText(/Medio de pago/), "Efectivo");
    await user.click(again.getByRole("button", { name: "Registrar pago" }));
    await waitFor(() => expect(posted).toHaveLength(3));
    expect(posted[2].requestId).not.toBe(posted[0].requestId);
  });

  // Scenario: Mismo identificador con otros datos
  it("si la solicitud ya se usó, refresca la cuenta y pide revisarla en vez de reenviar", async () => {
    server.use(
      http.post("*/patients/1/payments", () =>
        HttpResponse.json({ type: "/errors/payment-request-reused", status: 409, detail: "…" }, { status: 409 })),
    );
    const { user, dialog } = await openRegister();
    const before = accountRequests;
    await user.type(dialog.getByLabelText(/Monto/), "40");
    await user.selectOptions(dialog.getByLabelText(/Medio de pago/), "Plin");
    await user.click(dialog.getByRole("button", { name: "Registrar pago" }));
    expect(await dialog.findByRole("alert")).toHaveTextContent("revisa si figura en la cuenta");
    expect(dialog.getByRole("button", { name: "Registrar pago" })).toBeDisabled();
    await waitFor(() => expect(accountRequests).toBeGreaterThan(before));
  });

  it("un rechazo del servidor sobre un campo se muestra en ese campo", async () => {
    server.use(
      http.post("*/patients/1/payments", () =>
        HttpResponse.json(
          { status: 400, errors: [{ field: "amount", message: "El monto debe ser mayor que cero" }] },
          { status: 400 },
        )),
    );
    const { user, dialog } = await openRegister();
    await user.type(dialog.getByLabelText(/Monto/), "40");
    await user.selectOptions(dialog.getByLabelText(/Medio de pago/), "Tarjeta");
    await user.click(dialog.getByRole("button", { name: "Registrar pago" }));
    expect(await dialog.findByText("El monto debe ser mayor que cero")).toBeInTheDocument();
  });
});

describe("Anular un pago", () => {
  // Scenario: Acción no ofrecida
  it("no se ofrece si el servidor dice que quien mira no puede", async () => {
    account.payments = [{ ...PAYMENT, annullable: false }];
    renderScreen();
    expect(await screen.findByRole("button", { name: /Constancia del pago/ })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Anular el pago/ })).not.toBeInTheDocument();
  });

  it("exige un motivo, anula y refresca la cuenta", async () => {
    let body: unknown;
    server.use(
      http.post("*/patients/1/payments/7/annulment", async ({ request }) => {
        body = await request.json();
        account = { balance: 190, charges: [CHARGE], payments: [{ ...PAYMENT, annullable: false, annulment: ANNULMENT }] };
        return HttpResponse.json(account.payments[0], { status: 201 });
      }),
    );
    const user = userEvent.setup();
    renderScreen();
    await user.click(await screen.findByRole("button", { name: /Anular el pago/ }));
    const dialog = within(await screen.findByRole("dialog", { name: "Anular pago" }));
    await user.click(dialog.getByRole("button", { name: "Anular pago" }));
    expect(await dialog.findByText("El motivo es obligatorio")).toBeInTheDocument();
    expect(body).toBeUndefined();

    await user.type(dialog.getByLabelText(/Motivo/), "monto equivocado");
    await user.click(dialog.getByRole("button", { name: "Anular pago" }));
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
    expect(body).toEqual({ reason: "monto equivocado" });
    await waitFor(() => expect(screen.getByRole("group", { name: "Saldo" })).toHaveTextContent(/190\.00/));
  });

  it("si ya no puede (cambió el día), muestra el motivo del servidor", async () => {
    const detail = "Solo el administrador puede anular este pago.";
    server.use(
      http.post("*/patients/1/payments/7/annulment", () =>
        HttpResponse.json({ type: "/errors/payment-annulment-forbidden", status: 403, detail }, { status: 403 })),
    );
    const user = userEvent.setup();
    renderScreen();
    await user.click(await screen.findByRole("button", { name: /Anular el pago/ }));
    const dialog = within(await screen.findByRole("dialog", { name: "Anular pago" }));
    await user.type(dialog.getByLabelText(/Motivo/), "x");
    await user.click(dialog.getByRole("button", { name: "Anular pago" }));
    expect(await dialog.findByRole("alert")).toHaveTextContent(detail);
  });
});

describe("Constancia de pago", () => {
  // Scenarios: Sin tratamientos · El saldo no cambia al volver a emitirlo
  it("muestra lo que dirá el PDF, con el saldo fijado y sin ningún tratamiento", async () => {
    account.balance = 999;
    const { dialog } = await openReceipt();
    const receipt = screen.getByRole("dialog");
    expect(receipt).toHaveTextContent("Luis Paz");
    expect(receipt).toHaveTextContent(/Saldo pendiente después de este pagoS\/\s40\.00/);
    expect(receipt).not.toHaveTextContent("Resina");
    expect(receipt).not.toHaveTextContent("999");
    expect(dialog.getByText("Constancia interna. No reemplaza la boleta, factura o recibo por honorarios electrónico.")).toBeInTheDocument();
  });

  it("el de un pago anulado dice ANULADO", async () => {
    account.payments = [{ ...PAYMENT, annullable: false, annulment: ANNULMENT }];
    const { dialog } = await openReceipt();
    expect(dialog.getByText("ANULADO")).toBeInTheDocument();
  });

  // Scenario: Dispositivo que no comparte archivos
  it("sin compartir archivos ofrece descargar y el chat, en otra pestaña", async () => {
    const { dialog } = await openReceipt();
    expect(dialog.queryByRole("button", { name: "Compartir" })).not.toBeInTheDocument();
    const link = dialog.getByRole("link", { name: "Abrir WhatsApp" });
    expect(link).toHaveAttribute("href", expect.stringMatching(/^https:\/\/wa\.me\/51987654321\?text=Hola/));
    expect(link).toHaveAttribute("target", "_blank");
    expect(link).toHaveAttribute("rel", expect.stringContaining("noopener"));
  });

  it("descarga el PDF con su nombre", async () => {
    const createObjectURL = vi.fn((file: File) => `blob:${file.name}`);
    Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() });
    const click = vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => undefined);
    const { dialog } = await openReceipt();
    fireEvent.click(dialog.getByRole("button", { name: "Descargar PDF" }));
    expect(createObjectURL.mock.calls[0][0].name).toBe("constancia-7.pdf");
    expect(click).toHaveBeenCalledOnce();
  });

  // Scenarios: Compartir desde el celular · Compartir cancelado
  it("comparte el archivo si el dispositivo lo admite; cancelar no es un error y un fallo sí", async () => {
    const share = vi.fn<(data: ShareData) => Promise<void>>().mockRejectedValueOnce(new DOMException("", "AbortError"));
    Object.defineProperty(navigator, "share", { configurable: true, value: share });
    Object.defineProperty(navigator, "canShare", { configurable: true, value: (data: ShareData) => Boolean(data.files) });

    const { dialog } = await openReceipt();
    fireEvent.click(dialog.getByRole("button", { name: "Compartir" }));
    await waitFor(() => expect(share).toHaveBeenCalledOnce());
    expect(share.mock.calls[0][0].files?.[0]).toMatchObject({ name: "constancia-7.pdf", type: "application/pdf" });
    expect(dialog.queryByRole("alert")).not.toBeInTheDocument();

    share.mockRejectedValueOnce(new DOMException("", "NotAllowedError"));
    fireEvent.click(dialog.getByRole("button", { name: "Compartir" }));
    expect(await dialog.findByRole("alert")).toHaveTextContent("No se pudo compartir");
  });

  it("sin teléfono utilizable no ofrece el chat", async () => {
    server.use(http.get("*/patients/1", () => HttpResponse.json({ ...PATIENT, phone: "987654321" })));
    const { dialog } = await openReceipt();
    expect(dialog.queryByRole("link", { name: "Abrir WhatsApp" })).not.toBeInTheDocument();
  });

  it("el chat de un menor es el de su responsable", async () => {
    server.use(
      http.get("*/patients/1", () =>
        HttpResponse.json({ ...PATIENT, birthDate: "2020-01-01", minor: true, guardianPhone: "+51 911 222 333" })),
    );
    const { dialog } = await openReceipt();
    expect(dialog.getByRole("link", { name: "Abrir WhatsApp" })).toHaveAttribute(
      "href",
      expect.stringContaining("wa.me/51911222333"),
    );
  });
});
