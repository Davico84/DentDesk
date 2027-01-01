import { describe, expect, it } from "vitest";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import type { PlatformSubscriptionDetailResponse } from "@/modules/core/services/generated/model";
import { renderConsole } from "../test/renderConsole";
import { CLINICS, PLANS, SONRISA_DETAIL } from "../test/platformFixtures";

const base = [
  http.get("*/platform/organizations", () => HttpResponse.json(CLINICS)),
  http.get("*/platform/plans", () => HttpResponse.json(PLANS)),
];
const detailHandler = (detail: () => PlatformSubscriptionDetailResponse) =>
  http.get("*/platform/organizations/7/subscription", () => HttpResponse.json(detail()));
const periods = () => within(screen.getByRole("list", { name: "Periodos" })).getAllByRole("listitem");

describe("Detalle de una clínica (add-platform-console)", () => {
  it("muestra los periodos del más reciente al más antiguo y el anulado marcado con su motivo", async () => {
    renderConsole("/platform/clinics/7", { handlers: [...base, detailHandler(() => SONRISA_DETAIL)] });

    expect(await screen.findByRole("heading", { name: "Sonrisa Norte" })).toBeInTheDocument();
    expect(screen.getByText("sonrisa-norte")).toBeInTheDocument();
    const rows = periods();
    expect(rows.map((row) => row.textContent)).toEqual([
      expect.stringContaining("Cortesía"),
      expect.stringContaining("op. 00123456"),
      expect.stringContaining("op. 00999999"),
    ]);
    expect(rows[2]).toHaveTextContent("Anulado");
    expect(rows[2]).toHaveTextContent("Era de otra clínica");
    expect(rows[0]).toHaveTextContent("Extensión por migración de datos");
    expect(screen.getByRole("list", { name: "Tramos de cobertura" })).toHaveTextContent("Cortesía");
  });

  it("si la clínica no existe, lo dice y ofrece volver a la lista", async () => {
    renderConsole("/platform/clinics/99", {
      handlers: [
        ...base,
        http.get("*/platform/organizations/99/subscription", () =>
          HttpResponse.json({ status: 404, detail: "No existe" }, { status: 404 }),
        ),
      ],
    });

    expect(await screen.findByText("No encontramos esa clínica")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Volver a las clínicas" })).toHaveAttribute("href", "/platform/clinics");
  });
});

describe("Anular el último periodo vigente (add-platform-console)", () => {
  it("solo el último sin anular ofrece Anular", async () => {
    renderConsole("/platform/clinics/7", { handlers: [...base, detailHandler(() => SONRISA_DETAIL)] });

    await screen.findByRole("list", { name: "Periodos" });
    const rows = periods();
    expect(within(rows[0]).getByRole("button", { name: "Anular" })).toBeInTheDocument();
    expect(within(rows[1]).queryByRole("button", { name: "Anular" })).not.toBeInTheDocument();
    expect(within(rows[2]).queryByRole("button", { name: "Anular" })).not.toBeInTheDocument();
  });

  it("anula con motivo, avisa que deja de cubrir y el periodo queda anulado", async () => {
    const user = userEvent.setup();
    let detail = SONRISA_DETAIL;
    let sent: unknown;
    renderConsole("/platform/clinics/7", {
      handlers: [
        ...base,
        detailHandler(() => detail),
        http.post("*/platform/organizations/7/subscription/periods/31/annulment", async ({ request }) => {
          sent = await request.json();
          detail = {
            ...detail,
            periods: detail.periods.map((p) =>
              p.id === 31 ? { ...p, annulment: { reason: "Se dio por error", annulledAt: "2027-01-04T15:00:00Z" } } : p,
            ),
          };
          return HttpResponse.json(detail.periods[0]);
        }),
      ],
    });

    await screen.findByRole("list", { name: "Periodos" });
    await user.click(within(periods()[0]).getByRole("button", { name: "Anular" }));
    const dialog = await screen.findByRole("dialog");
    expect(dialog).toHaveTextContent("Deja de cubrir al instante");
    await user.click(within(dialog).getByRole("button", { name: "Anular" }));
    expect(await within(dialog).findByText("El motivo es obligatorio")).toBeInTheDocument();

    await user.type(within(dialog).getByLabelText(/motivo/i), "Se dio por error");
    await user.click(within(dialog).getByRole("button", { name: "Anular" }));

    expect(await screen.findByText(/Anulado el .*Se dio por error/)).toBeInTheDocument();
    expect(sent).toEqual({ reason: "Se dio por error" });
  });

  it("si apareció un periodo posterior, explica que hay que anular primero el más reciente y refresca", async () => {
    const user = userEvent.setup();
    let reads = 0;
    renderConsole("/platform/clinics/7", {
      handlers: [
        ...base,
        http.get("*/platform/organizations/7/subscription", () => {
          reads += 1;
          return HttpResponse.json(SONRISA_DETAIL);
        }),
        http.post("*/platform/organizations/7/subscription/periods/31/annulment", () =>
          HttpResponse.json({ status: 409, type: "/errors/subscription-period-not-last", detail: "x" }, { status: 409 }),
        ),
      ],
    });

    await screen.findByRole("list", { name: "Periodos" });
    await user.click(within(periods()[0]).getByRole("button", { name: "Anular" }));
    const dialog = await screen.findByRole("dialog");
    await user.type(within(dialog).getByLabelText(/motivo/i), "Error");
    await user.click(within(dialog).getByRole("button", { name: "Anular" }));

    expect(await within(dialog).findByRole("alert")).toHaveTextContent("anula primero ese");
    expect(reads).toBeGreaterThanOrEqual(2);
  });
});
