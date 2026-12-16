import { afterEach, describe, expect, it, vi } from "vitest";
import { receiptPhone, receiptWhatsappUrl } from "./receiptWhatsapp";

// Scenarios de "Entregar la constancia por WhatsApp": a quién y con qué número (add-patient-billing D7).
describe("receiptWhatsappUrl", () => {
  // Scenario: Abrir el chat del paciente
  it("abre el chat del número, con espacios o sin ellos, con un texto sin montos ni tratamientos", () => {
    const url = new URL(receiptWhatsappUrl("+51 987 654 321", "Clínica Peñaflor")!);
    expect(url.origin + url.pathname).toBe("https://wa.me/51987654321");
    expect(url.searchParams.get("text")).toBe("Hola, te compartimos la constancia de tu pago en Clínica Peñaflor.");
  });

  // Scenario: Sin teléfono utilizable
  it.each([undefined, "", "987654321", "+51", "+1234567", "+1234567890123456", "+51 anexo 987654"])(
    "con el teléfono %s no hay enlace",
    (phone) => {
      expect(receiptWhatsappUrl(phone, "Clínica")).toBeNull();
    },
  );
});

describe("receiptPhone", () => {
  afterEach(() => vi.useRealTimers());

  it("la mayoría de edad se cumple según el día de la clínica, en cualquier zona del navegador", () => {
    const patient = { birthDate: "2008-12-14", phone: "+51911111111", guardianPhone: "+51922222222" };
    vi.useFakeTimers({ now: new Date("2026-12-14T04:59:00Z") }); // 13 dic, 23:59 en Lima
    expect(receiptPhone(patient)).toBe("+51922222222");
    vi.setSystemTime(new Date("2026-12-14T05:00:00Z")); // 14 dic, 00:00 en Lima
    expect(receiptPhone(patient)).toBe("+51911111111");
  });

  // Scenario: Paciente menor
  it("el de un menor es siempre el de su responsable", () => {
    const minor = { birthDate: "2020-01-01", phone: "+51911111111", guardianPhone: "+51922222222" };
    expect(receiptPhone(minor)).toBe("+51922222222");
    expect(receiptPhone({ ...minor, guardianPhone: undefined })).toBeUndefined();
    expect(receiptPhone({ ...minor, birthDate: "1990-01-01" })).toBe("+51911111111");
  });
});
