import { describe, expect, it } from "vitest";
import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { Breadcrumbs } from "./Breadcrumbs";

// update-patient-detail-layout D5 (Scenario: Nombres accesibles, la parte de las migas).

function renderCrumbs() {
  return render(
    <MemoryRouter>
      <Breadcrumbs items={[{ label: "Pacientes", to: "/patients?q=ana" }, { label: "Ficha del paciente" }]} />
    </MemoryRouter>,
  );
}

describe("Breadcrumbs", () => {
  it("se anuncia como navegación de ubicación", () => {
    renderCrumbs();
    expect(screen.getByRole("navigation", { name: "Ubicación" })).toBeInTheDocument();
  });

  it("enlaza los pasos anteriores y marca el último como página actual, sin enlace", () => {
    renderCrumbs();
    const nav = screen.getByRole("navigation", { name: "Ubicación" });
    expect(within(nav).getByRole("link", { name: "Pacientes" })).toHaveAttribute("href", "/patients?q=ana");
    expect(within(nav).queryByRole("link", { name: "Ficha del paciente" })).not.toBeInTheDocument();
    expect(within(nav).getByText("Ficha del paciente")).toHaveAttribute("aria-current", "page");
  });

  it("los separadores no se leen", () => {
    renderCrumbs();
    const items = within(screen.getByRole("navigation", { name: "Ubicación" })).getAllByRole("listitem");
    expect(items).toHaveLength(2);
  });
});
