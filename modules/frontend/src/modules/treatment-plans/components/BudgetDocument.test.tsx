import { describe, expect, it } from "vitest";
import { render, screen, within } from "@testing-library/react";
import type { PatientResponse, TreatmentPlanResponse } from "@/modules/core/services/generated/model";
import { BudgetDocument } from "./BudgetDocument";

// Scenarios "Contenido del presupuesto impreso" y "Firmas del presupuesto impreso"
// (update-treatment-plans-printable-budget 2.3).
const ADULT = {
  id: 1,
  fullName: "Ana Torres",
  documentType: "DNI",
  document: "45678912",
  birthDate: "1990-05-10",
  status: "ACTIVE",
} as unknown as PatientResponse;

const CHILD = {
  id: 2,
  fullName: "Leo Torres",
  documentType: "DNI",
  document: "78912345",
  birthDate: "2018-03-02",
  guardianName: "Ana Torres",
  guardianRelationship: "MOTHER",
  guardianDocument: "45678912",
  status: "ACTIVE",
} as unknown as PatientResponse;

const RESINA = {
  id: 11,
  procedureId: 1,
  procedureName: "Resina simple",
  procedureCode: "D2330",
  price: 120,
  locationKind: "TOOTH",
  teeth: [16],
  surfaces: ["MESIAL", "OCLUSAL"],
  position: 0,
};
const PROFILAXIS = {
  id: 12,
  procedureId: 2,
  procedureName: "Profilaxis",
  price: 70,
  locationKind: "GENERAL",
  teeth: [],
  surfaces: [],
  position: 1,
};

function plan(status: string, items: object[] = [RESINA, PROFILAXIS]): TreatmentPlanResponse {
  const accepted = ["ACEPTADO", "FINALIZADO", "ABANDONADO"].includes(status);
  return {
    id: 42,
    patientId: 1,
    status,
    createdAt: "2026-12-01T15:00:00Z",
    blocks: [
      {
        id: 70,
        number: 1,
        status: accepted ? "ACEPTADO" : status,
        presentedAt: "2026-12-02T15:00:00Z",
        total: 190,
        items,
        ...(accepted
          ? {
              acceptedAt: "2026-12-03T15:00:00Z",
              approvedAmount: 190,
              signer: { fullName: "Dra. Ríos", copNumber: "12345", licensedUntil: "2027-12-31" },
            }
          : {}),
      },
    ],
    ...(accepted ? { approvedAmount: 190, realizedAmount: 120, pendingAmount: 70 } : {}),
  } as unknown as TreatmentPlanResponse;
}

function renderDocument(p: TreatmentPlanResponse, patient = ADULT, logoUrl: string | null = null) {
  return render(<BudgetDocument organizationName="Clínica Sonrisas" logoUrl={logoUrl} patient={patient} plan={p} />);
}

describe("BudgetDocument", () => {
  it("documento de un presupuesto presentado: ítems, total, fecha y nota", () => {
    renderDocument(plan("PRESENTADO"));

    const rows = screen.getAllByRole("row");
    expect(within(rows[1]).getByText("Resina simple")).toBeInTheDocument();
    expect(within(rows[1]).getByText("16 · M O")).toBeInTheDocument();
    expect(within(rows[1]).getByText(/120\.00/)).toBeInTheDocument();
    expect(within(rows[2]).getByText("Profilaxis")).toBeInTheDocument();
    expect(within(rows[2]).getByText("General")).toBeInTheDocument();
    expect(within(rows[2]).getByText(/70\.00/)).toBeInTheDocument();
    expect(screen.getByText(/190\.00/)).toBeInTheDocument();
    expect(screen.getByText("N° 42-1")).toBeInTheDocument();
    expect(screen.getByText(/2 de diciembre de 2026/)).toBeInTheDocument();
    expect(screen.getByText(/los precios pueden variar/i)).toBeInTheDocument();
    expect(screen.getByText("Ana Torres")).toBeInTheDocument();
    expect(screen.getByText("DNI 45678912")).toBeInTheDocument();
  });

  it("clínica sin logo propio: solo el nombre, sin el logo del producto", () => {
    renderDocument(plan("PRESENTADO"));

    expect(screen.getByText("Clínica Sonrisas")).toBeInTheDocument();
    expect(screen.queryByRole("img")).not.toBeInTheDocument();
  });

  it("clínica con logo: lo muestra junto al nombre", () => {
    renderDocument(plan("PRESENTADO"), ADULT, "https://cdn.test/logo.png");

    expect(screen.getByRole("img", { name: "Logo de la clínica" })).toHaveAttribute("src", "https://cdn.test/logo.png");
  });

  it("paciente menor de edad: tutor con parentesco y documento, y firma del paciente o tutor", () => {
    renderDocument(plan("PRESENTADO"), CHILD);

    expect(screen.getByText(/Ana Torres \(Madre\) · Documento 45678912/)).toBeInTheDocument();
    expect(screen.getByText("Paciente o tutor")).toBeInTheDocument();
  });

  it("adulto: la firma dice solo Paciente", () => {
    renderDocument(plan("PRESENTADO"));

    expect(screen.getByText("Paciente")).toBeInTheDocument();
    expect(screen.queryByText("Paciente o tutor")).not.toBeInTheDocument();
  });

  it("sin avance ni saldo: un plan aceptado con un ítem realizado no muestra progreso ni pendiente", () => {
    renderDocument(plan("ACEPTADO", [{ ...RESINA, progress: "REALIZADO", treatmentId: 5 }, PROFILAXIS]));

    expect(screen.queryByText(/realizado/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/pendiente/i)).not.toBeInTheDocument();
    expect(screen.queryByText(/saldo/i)).not.toBeInTheDocument();
  });

  it("presupuesto aceptado: fecha de aceptación, monto aprobado y firmante con COP", () => {
    renderDocument(plan("ACEPTADO"));

    expect(screen.getByText(/3 de diciembre de 2026/)).toBeInTheDocument();
    expect(screen.getByText("Monto aprobado:")).toBeInTheDocument();
    const signatures = screen.getByRole("region", { name: "Firmas" });
    expect(within(signatures).getByText("Dra. Ríos")).toBeInTheDocument();
    expect(within(signatures).getByText("COP 12345")).toBeInTheDocument();
  });

  it("presupuesto solo presentado: líneas en blanco del profesional, sin aceptación ni monto aprobado", () => {
    renderDocument(plan("PRESENTADO"));

    const signatures = screen.getByRole("region", { name: "Firmas" });
    expect(within(signatures).getByText(/Nombre: _+/)).toBeInTheDocument();
    expect(within(signatures).getByText(/COP: _+/)).toBeInTheDocument();
    expect(screen.queryByText(/Aceptado el/)).not.toBeInTheDocument();
    expect(screen.queryByText(/Monto aprobado/)).not.toBeInTheDocument();
  });

  it("plan cerrado: muestra su estado", () => {
    const { unmount } = renderDocument(plan("FINALIZADO"));
    expect(screen.getByText("Finalizado")).toBeInTheDocument();
    unmount();

    renderDocument(plan("ABANDONADO"));
    expect(screen.getByText("Abandonado")).toBeInTheDocument();
  });
});
