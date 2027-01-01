import { describe, expect, it } from "vitest";
import { apiPathname, isSessionPath, sessionScope } from "./sessionRouting";

describe("sessionRouting (add-platform-console design.md D4)", () => {
  it.each([
    ["/platform/organizations", "/api", "/platform/organizations"],
    ["/api/platform/organizations?x=1", "/api", "/platform/organizations"],
    ["http://localhost:8080/api/platform/auth/refresh", "http://localhost:8080/api", "/platform/auth/refresh"],
    ["/patients", "http://localhost:8080/api", "/patients"],
    ["/api", "/api", "/"],
  ])("apiPathname(%s, %s) = %s", (url, base, expected) => {
    expect(apiPathname(url, base)).toBe(expected);
  });

  it("solo /platform y lo que cuelga de él es de la plataforma", () => {
    expect(sessionScope("/platform/organizations")).toBe("platform");
    expect(sessionScope("/platform")).toBe("platform");
    expect(sessionScope("/platforms")).toBe("clinic");
    expect(sessionScope("/auth/refresh")).toBe("clinic");
  });

  it("las rutas de sesión de las dos sesiones no se reintentan; el cambio de contraseña sí", () => {
    for (const path of ["/auth/login", "/auth/refresh", "/auth/logout", "/platform/auth/refresh", "/platform/auth/logout"]) {
      expect(isSessionPath(path)).toBe(true);
    }
    expect(isSessionPath("/auth/password")).toBe(false);
    expect(isSessionPath("/platform/organizations")).toBe(false);
  });
});
