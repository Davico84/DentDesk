import { describe, expect, it } from "vitest";
import { canAccess, sectionById, sections, type SectionConfig } from "./sections";
import { navItemsFor } from "@/modules/core/components/shell/navItems";

describe("sections — una sola fuente de verdad (add-app-shell)", () => {
  it("ids y rutas son únicos: una ruta no puede tener dos políticas", () => {
    expect(new Set(sections.map((s) => s.id)).size).toBe(sections.length);
    expect(new Set(sections.map((s) => s.path)).size).toBe(sections.length);
  });

  // Scenario: Ítem sin roles visible para todos
  it("una sección sin roles la ven todos; con roles, solo esos", () => {
    expect(canAccess(sectionById("patients"), "MEMBER")).toBe(true);
    expect(canAccess(sectionById("patients"), "ADMIN")).toBe(true);
    expect(canAccess(sectionById("branding"), "MEMBER")).toBe(false);
    expect(canAccess(sectionById("branding"), "ADMIN")).toBe(true);
    // add-appointments: la agenda la usa todo el personal; el horario lo edita solo el ADMIN.
    expect(canAccess(sectionById("appointments"), "MEMBER")).toBe(true);
    expect(canAccess(sectionById("business-hours"), "MEMBER")).toBe(false);
    expect(canAccess(sectionById("business-hours"), "ADMIN")).toBe(true);
    // add-treatments: el tarifario lo edita solo el ADMIN.
    expect(canAccess(sectionById("procedures"), "MEMBER")).toBe(false);
    expect(canAccess(sectionById("procedures"), "ADMIN")).toBe(true);
    // add-patient-billing: la caja del día la ve solo el ADMIN.
    expect(canAccess(sectionById("cash-register"), "MEMBER")).toBe(false);
    expect(canAccess(sectionById("cash-register"), "ADMIN")).toBe(true);
    // add-subscriptions: la suscripción la ve solo el ADMIN.
    expect(canAccess(sectionById("subscription"), "MEMBER")).toBe(false);
    expect(canAccess(sectionById("subscription"), "ADMIN")).toBe(true);
  });

  it("los roles salen del contrato: uno mal escrito no compila", () => {
    // @ts-expect-error "ADMN" no es un UserResponseRole
    const typo: SectionConfig = { id: "branding", path: "/x", roles: ["ADMN"] };
    expect(typo).toBeDefined();
  });

  // Scenario: Menú y rutas derivados de la misma configuración
  it("el menú filtra por rol y toma la ruta de la sección", () => {
    expect(navItemsFor("MEMBER").map((i) => i.label)).toEqual(["Inicio", "Pacientes", "Agenda"]);
    expect(navItemsFor("ADMIN").map((i) => [i.label, i.to])).toEqual([
      ["Inicio", "/"],
      ["Pacientes", "/patients"],
      ["Agenda", "/appointments"],
      ["Caja", "/cash-register"],
      ["Marca", "/settings/branding"],
      ["Personal", "/settings/staff"],
      ["Horario de atención", "/settings/business-hours"],
      ["Tarifario", "/settings/procedures"],
      ["Suscripción", "/settings/subscription"],
    ]);
  });
});
