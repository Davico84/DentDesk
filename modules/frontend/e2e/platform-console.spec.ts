import { expect, test, type Page } from "@playwright/test";

// add-platform-console: la consola de punta a punta con la API simulada por `page.route` (solo fetch/xhr), como
// app-shell.spec.ts. Cubre login → lista → detalle → pago → fechas, y que la sesión de la clínica abierta en el mismo
// navegador sigue viva al entrar y salir de la consola.

const CLINIC_USER = {
  id: 7, email: "ana@clinica.test", fullName: "Ana Test", role: "ADMIN",
  organizationId: 1, organizationName: "Clínica Sonrisas", organizationSlug: "clinica-sonrisas",
};
const status = (over: Record<string, unknown>) => ({
  state: "ACTIVE", trialEndsOn: "2026-11-13", coveredUntil: "2027-01-28", readOnlyFrom: "2027-02-05",
  daysLeft: 24, expiresSoon: false, planCode: "BASIC", planName: "Básico", ...over,
});
const CLINICS = [
  { organizationId: 3, name: "Dental Lima Sur", slug: "dental-lima-sur",
    status: status({ state: "READ_ONLY", coveredUntil: "2026-12-02", readOnlyFrom: "2026-12-10", daysLeft: -33 }) },
  { organizationId: 7, name: "Sonrisa Norte", slug: "sonrisa-norte",
    status: status({ state: "GRACE", coveredUntil: "2026-12-28", readOnlyFrom: "2027-01-05", daysLeft: -7 }) },
];
const PERIOD = {
  id: 30, kind: "PAYMENT", planCode: "BASIC", planName: "Básico", coversFrom: "2026-11-14", coversUntil: "2026-12-28",
  amount: 120, months: 1, transferredOn: "2026-11-12", operationNumber: "00123456",
  registeredAt: "2026-11-12T15:00:00Z", registeredByName: "Root",
};

interface Calls { clinicLogout: number; payments: unknown[] }

async function mockApi(page: Page): Promise<Calls> {
  const calls: Calls = { clinicLogout: 0, payments: [] };
  let platformSession = false;
  let paid = false;
  await page.route("**/*", async (route) => {
    const req = route.request();
    if (!["fetch", "xhr"].includes(req.resourceType())) return route.fallback();
    const path = new URL(req.url()).pathname.replace(/^\/api/, "");
    const json = (body: unknown, status = 200) =>
      route.fulfill({ status, contentType: "application/json", body: JSON.stringify(body) });
    const session = { accessToken: "p", email: "root@dentdesk.test", sessionExpiresAt: "2027-01-04T23:00:00Z" };

    // Sesión de la clínica: siempre abierta en este navegador.
    if (path === "/auth/refresh") return json({ accessToken: "c", user: CLINIC_USER });
    if (path === "/auth/logout") {
      calls.clinicLogout += 1;
      return route.fulfill({ status: 204 });
    }
    if (path === "/organizations/me/branding") return json({});
    if (path === "/me/subscription") return json({ readOnly: false, modules: [] });

    // Sesión de plataforma.
    if (path === "/platform/auth/refresh") return platformSession ? json(session) : json({ status: 401 }, 401);
    if (path === "/platform/auth/login") {
      platformSession = true;
      return json(session);
    }
    if (path === "/platform/auth/logout") {
      platformSession = false;
      return route.fulfill({ status: 204 });
    }
    if (path === "/platform/organizations") return json(CLINICS);
    if (path === "/platform/plans") return json([{ code: "BASIC", name: "Básico", listPrice: 120, active: true, modules: [] }]);
    if (path === "/platform/organizations/7/subscription") {
      const periods = paid
        ? [{ ...PERIOD, id: 40, coversFrom: "2026-12-29", coversUntil: "2027-01-28", operationNumber: "00456789" }, PERIOD]
        : [PERIOD];
      return json({ organizationId: 7, name: "Sonrisa Norte", slug: "sonrisa-norte", status: CLINICS[1].status, periods });
    }
    if (path === "/platform/organizations/7/subscription/payments") {
      calls.payments.push(req.postDataJSON());
      paid = true;
      return json({ ...PERIOD, id: 40, coversFrom: "2026-12-29", coversUntil: "2027-01-28" }, 201);
    }
    return json([]);
  });
  return calls;
}

test("login de plataforma → lista → detalle → registrar pago → ver las fechas cubiertas", async ({ page }) => {
  const calls = await mockApi(page);

  await page.goto("/platform/clinics");
  await expect(page).toHaveURL(/\/platform\/login$/);
  await page.getByLabel("Correo").fill("root@dentdesk.test");
  await page.getByLabel("Contraseña", { exact: false }).first().fill("clave-123");
  await page.getByRole("button", { name: "Entrar" }).click();

  await expect(page.getByRole("heading", { name: "Clínicas" })).toBeVisible();
  await page.getByRole("link", { name: /Sonrisa Norte/ }).click();
  await expect(page.getByRole("heading", { name: "Sonrisa Norte" })).toBeVisible();

  await page.getByRole("button", { name: "Registrar pago" }).click();
  const dialog = page.getByRole("dialog");
  await expect(dialog.getByLabel("Monto total (S/)")).toHaveValue("120.00");
  await dialog.getByLabel("N.º de operación").fill("00456789");
  await dialog.getByRole("button", { name: "Revisar pago" }).click();
  await expect(dialog).toContainText("sonrisa-norte");
  await dialog.getByRole("button", { name: "Registrar pago" }).click();

  await expect(dialog.getByRole("status")).toContainText(/29 dic\.? 2026/);
  await expect(dialog.getByRole("status")).toContainText(/28 ene\.? 2027/);
  expect(calls.payments).toHaveLength(1);
  await dialog.getByRole("button", { name: "Listo" }).click();
  await expect(page.getByText(/op\. 00456789/)).toBeVisible();
});

test("la sesión de la clínica sigue abierta al entrar y salir de la consola", async ({ page }) => {
  const calls = await mockApi(page);

  await page.goto("/");
  await expect(page.getByText("Clínica Sonrisas").first()).toBeVisible();

  await page.goto("/platform/login");
  await page.getByLabel("Correo").fill("root@dentdesk.test");
  await page.getByLabel("Contraseña", { exact: false }).first().fill("clave-123");
  await page.getByRole("button", { name: "Entrar" }).click();
  await expect(page.getByRole("heading", { name: "Clínicas" })).toBeVisible();
  await expect(page.getByText("Clínica Sonrisas")).toHaveCount(0); // la consola no muestra la clínica abierta

  await page.getByRole("button", { name: "Cerrar sesión" }).click();
  await expect(page).toHaveURL(/\/platform\/login$/);
  expect(calls.clinicLogout).toBe(0);

  await page.goto("/");
  await expect(page.getByText("Clínica Sonrisas").first()).toBeVisible();
});
