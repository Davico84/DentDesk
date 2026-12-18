import { describe, expect, it } from "vitest";
import { render, screen } from "@testing-library/react";
import { User } from "lucide-react";
import { InfoCard, InfoGroup, InfoRow } from "./InfoCard";

// update-patient-detail-layout D6: props opcionales; sin ellas, igual que antes.

describe("InfoCard / InfoRow", () => {
  it("sin props opcionales, un dato vacío se ve como «—»", () => {
    render(
      <InfoCard title="Contacto">
        <InfoRow label="Correo" value="" />
      </InfoCard>,
    );
    expect(screen.getByRole("heading", { name: "Contacto" })).toBeInTheDocument();
    expect(screen.getByText("—")).toBeInTheDocument();
  });

  it("una fila fuera de una tarjeta también usa «—»", () => {
    render(
      <dl>
        <InfoRow label="Correo" value={null} />
      </dl>,
    );
    expect(screen.getByText("—")).toBeInTheDocument();
  });

  it("el emptyLabel de la tarjeta llega a sus filas, y la fila puede tener el suyo", () => {
    render(
      <InfoCard title="Contacto" emptyLabel="No registrado" ruled>
        <InfoRow label="Correo" value={undefined} />
        <InfoRow label="Dirección" value="" emptyLabel="Sin dirección" />
        <InfoRow label="Teléfono" value="+51987654321" />
      </InfoCard>,
    );
    expect(screen.getByText("No registrado")).toBeInTheDocument();
    expect(screen.getByText("Sin dirección")).toBeInTheDocument();
    expect(screen.getByText("+51987654321")).toBeInTheDocument();
  });

  it("muestra el ícono decorativo, la marca y el pie", () => {
    render(
      <InfoCard title="Anamnesis" icon={User} badge={<span>Solo lectura</span>} footer={<p>Nota</p>}>
        <InfoRow label="Alergias" value="Penicilina" />
      </InfoCard>,
    );
    expect(screen.getByRole("heading", { name: "Anamnesis" })).toBeInTheDocument();
    expect(screen.getByText("Solo lectura")).toBeInTheDocument();
    expect(screen.getByText("Nota")).toBeInTheDocument();
  });
});

describe("InfoGroup", () => {
  it("reúne dos tarjetas en un mismo recuadro", () => {
    render(
      <InfoGroup>
        <InfoCard title="Datos personales" bare>
          <InfoRow label="Sexo" value="Femenino" />
        </InfoCard>
        <InfoCard title="Contacto" bare>
          <InfoRow label="Correo" value="ada@demo.test" />
        </InfoCard>
      </InfoGroup>,
    );
    expect(screen.getAllByRole("heading")).toHaveLength(2);
  });

  it("con un solo hijo, lo muestra solo", () => {
    render(
      <InfoGroup>
        <InfoCard title="Contacto de emergencia" bare>
          <InfoRow label="Nombre" value="Grace" />
        </InfoCard>
      </InfoGroup>,
    );
    expect(screen.getAllByRole("heading")).toHaveLength(1);
  });
});
