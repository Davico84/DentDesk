import { describe, expect, it } from "vitest";
import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { renderConsole } from "../test/renderConsole";

const unpriced = { code: "BASIC", name: "Básico", active: true, modules: [] };

describe("Precios de los planes (add-platform-console)", () => {
  it("fija el precio de un plan que no tenía, con confirmación", async () => {
    const user = userEvent.setup();
    let price: number | undefined;
    renderConsole("/platform/plans", {
      handlers: [
        http.get("*/platform/plans", () => HttpResponse.json([{ ...unpriced, listPrice: price }])),
        http.put("*/platform/plans/BASIC/list-price", async ({ request }) => {
          price = ((await request.json()) as { listPrice: number }).listPrice;
          return HttpResponse.json({ ...unpriced, listPrice: price });
        }),
      ],
    });

    expect(await screen.findByText("Sin precio todavía")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Fijar precio" }));
    const dialog = await screen.findByRole("dialog");
    await user.type(within(dialog).getByLabelText(/precio mensual/i), "120");
    await user.click(within(dialog).getByRole("button", { name: "Revisar precio" }));
    expect(dialog).toHaveTextContent("Los pagos ya registrados no cambian");
    await user.click(within(dialog).getByRole("button", { name: "Cambiar precio" }));

    expect(await screen.findByText(/S\/\s?120\.00/)).toBeInTheDocument();
    expect(price).toBe(120);
  });

  it.each([["0"], ["-5"], ["12.345"]])("un precio como %s se marca y no cambia nada", async (value) => {
    const user = userEvent.setup();
    let put = false;
    renderConsole("/platform/plans", {
      handlers: [
        http.get("*/platform/plans", () => HttpResponse.json([unpriced])),
        http.put("*/platform/plans/BASIC/list-price", () => {
          put = true;
          return HttpResponse.json(unpriced);
        }),
      ],
    });

    await user.click(await screen.findByRole("button", { name: "Fijar precio" }));
    const dialog = await screen.findByRole("dialog");
    await user.type(within(dialog).getByLabelText(/precio mensual/i), value);
    await user.click(within(dialog).getByRole("button", { name: "Revisar precio" }));

    expect(within(dialog).getByLabelText(/precio mensual/i)).toHaveAttribute("aria-invalid", "true");
    expect(within(dialog).queryByRole("button", { name: "Cambiar precio" })).not.toBeInTheDocument();
    expect(put).toBe(false);
  });

  it("si la API rechaza el cambio, lo dice y el plan conserva su precio", async () => {
    const user = userEvent.setup();
    renderConsole("/platform/plans", {
      handlers: [
        http.get("*/platform/plans", () => HttpResponse.json([{ ...unpriced, listPrice: 100 }])),
        http.put("*/platform/plans/BASIC/list-price", () =>
          HttpResponse.json({ status: 400, detail: "El precio admite hasta dos decimales" }, { status: 400 }),
        ),
      ],
    });

    await user.click(await screen.findByRole("button", { name: "Cambiar precio" }));
    const dialog = await screen.findByRole("dialog");
    const input = within(dialog).getByLabelText(/precio mensual/i);
    await user.clear(input);
    await user.type(input, "150");
    await user.click(within(dialog).getByRole("button", { name: "Revisar precio" }));
    await user.click(within(dialog).getByRole("button", { name: "Cambiar precio" }));

    expect(await within(dialog).findByRole("alert")).toHaveTextContent("El precio admite hasta dos decimales");
    expect(within(screen.getByRole("list", { name: "Planes", hidden: true })).getByText(/S\/\s?100\.00/)).toBeInTheDocument();
  });
});
