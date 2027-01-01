import { describe, expect, it } from "vitest";
import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { http, HttpResponse } from "msw";
import { renderWithProviders } from "@/test/utils";
import { LoginScreen } from "@/screens/auth/LoginScreen";
import { usePlatformSessionStore } from "@/store/usePlatformSessionStore";
import { renderConsole } from "../test/renderConsole";
import { CLINICS, PLATFORM_SESSION } from "../test/platformFixtures";

const clinicsHandler = http.get("*/platform/organizations", () => HttpResponse.json(CLINICS));

describe("Login de la consola (add-platform-console)", () => {
  it("con datos correctos lleva a la lista de clínicas", async () => {
    const user = userEvent.setup();
    const { router } = renderConsole("/platform/login", {
      loggedIn: false,
      handlers: [clinicsHandler, http.post("*/platform/auth/login", () => HttpResponse.json(PLATFORM_SESSION))],
    });

    await user.type(await screen.findByLabelText(/correo/i), "root@dentdesk.test");
    await user.type(screen.getByLabelText(/contraseña/i, { selector: "input" }), "clave-123");
    await user.click(screen.getByRole("button", { name: "Entrar" }));

    expect(await screen.findByRole("heading", { name: "Clínicas" })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/platform/clinics");
  });

  it("un rechazo muestra un solo mensaje y conserva el correo", async () => {
    const user = userEvent.setup();
    renderConsole("/platform/login", {
      loggedIn: false,
      handlers: [
        http.post("*/platform/auth/login", () =>
          HttpResponse.json({ status: 401, type: "/errors/invalid-credentials", detail: "x" }, { status: 401 }),
        ),
      ],
    });

    const email = await screen.findByLabelText(/correo/i);
    await user.type(email, "root@dentdesk.test");
    await user.type(screen.getByLabelText(/contraseña/i, { selector: "input" }), "mala");
    await user.click(screen.getByRole("button", { name: "Entrar" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Correo o contraseña incorrectos, o la cuenta está bloqueada por unos minutos.",
    );
    expect(email).toHaveValue("root@dentdesk.test");
  });

  it("cerrar sesión lleva al login y una recarga no la restaura", async () => {
    const user = userEvent.setup();
    let loggedOut = false;
    const { router } = renderConsole("/platform/clinics", {
      handlers: [
        clinicsHandler,
        http.post("*/platform/auth/logout", () => {
          loggedOut = true;
          return new HttpResponse(null, { status: 204 });
        }),
      ],
    });

    await user.click(await screen.findByRole("button", { name: "Cerrar sesión" }));

    await waitFor(() => expect(router.state.location.pathname).toBe("/platform/login"));
    expect(loggedOut).toBe(true);
    expect(usePlatformSessionStore.getState().accessToken).toBeNull();
    expect(router.state.location.search).toBe(""); // fue un cierre pedido, no una sesión vencida
  });

  it("con la sesión vencida, el login avisa", async () => {
    renderConsole("/platform/login?expired=1", { loggedIn: false });

    expect(await screen.findByText(/Tu sesión venció/)).toBeInTheDocument();
  });

  it("el login de la clínica no enlaza ni menciona la consola", () => {
    renderWithProviders(<LoginScreen />, { initialEntries: ["/auth/login"] });

    // "La plataforma para clínicas dentales" es el lema del producto, no la consola: se busca la consola en sí.
    expect(screen.queryByText(/consola|entrar a la plataforma|administrador de plataforma/i)).not.toBeInTheDocument();
    expect(screen.queryAllByRole("link").map((link) => link.getAttribute("href"))).not.toContainEqual(
      expect.stringContaining("/platform"),
    );
  });
});
