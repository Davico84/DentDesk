import { describe, expect, it } from "vitest";
import { receiptContent } from "./receiptContent";
import { pdfText, renderReceiptPdf } from "./renderReceiptPdf";

const PIXEL =
  "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

function content(annulled = false) {
  return receiptContent({
    clinicName: "Clínica Peñaflor",
    patientName: "Íñigo Muñoz",
    payment: {
      id: 42,
      amount: 200,
      method: "YAPE",
      paidOn: "2026-12-11",
      registeredAt: "2026-12-11T15:00:00Z",
      registeredByName: "Ana",
      balanceAfter: 40,
      annullable: false,
      ...(annulled ? { annulment: { reason: "x", annulledByName: "Ana", annulledAt: "2026-12-11T16:00:00Z" } } : {}),
    },
  });
}

/** El PDF como texto Latin-1: `jspdf` no comprime el contenido, así que sus cadenas se leen tal cual. */
async function textOf(file: File): Promise<string> {
  const bytes = await new Promise<ArrayBuffer>((resolve) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as ArrayBuffer);
    reader.readAsArrayBuffer(file);
  });
  return Array.from(new Uint8Array(bytes), (byte) => String.fromCharCode(byte)).join("");
}

describe("renderReceiptPdf", () => {
  it("produce un PDF con los datos, tildes y ñ incluidas", async () => {
    const file = await renderReceiptPdf(content(), null, null);
    expect(file).toMatchObject({ name: "constancia-42.pdf", type: "application/pdf" });
    const text = await textOf(file);
    expect(text.startsWith("%PDF-")).toBe(true);
    for (const expected of ["Clínica Peñaflor", "Íñigo Muñoz", "N° 000042", "Pago a cuenta", "Son: doscientos con 00/100 soles", "Ana", "S/ 200.00", "S/ 40.00", "Yape"]) {
      expect(text).toContain(`(${expected})`);
    }
    expect(text).toContain("(CONSTANCIA DE PAGO)");
    // Puede salir en dos líneas.
    expect(text).toContain("(Constancia interna. No reemplaza la boleta");
    expect(text).not.toContain("ANULADO");
  });

  it("el de un pago anulado dice ANULADO", async () => {
    expect(await textOf(await renderReceiptPdf(content(true), null, null))).toContain("(ANULADO)");
  });

  it("incrusta el logo, y con una imagen dañada sale igual sin él", async () => {
    expect(await textOf(await renderReceiptPdf(content(), { dataUrl: PIXEL, format: "PNG" }, null))).toContain("/Subtype /Image");
    const broken = await renderReceiptPdf(content(), { dataUrl: "data:image/png;base64,iVBORwEC", format: "PNG" }, null);
    expect(await textOf(broken)).toContain("(Clínica Peñaflor)");
  });
});

describe("renderReceiptPdf: marca y medidas", () => {
  it("usa el color de la clínica y, si no eligió, el del producto", async () => {
    // #0000ff y #7f1aa6 como los escribe el PDF: componentes de 0 a 1.
    expect(await textOf(await renderReceiptPdf(content(), null, "#0000ff"))).toMatch(/0\.? 0\.? 1\.? rg/);
    expect(await textOf(await renderReceiptPdf(content(), null, null))).toMatch(/0\.498 0\.102 0\.651 rg/);
  });

  it("la hoja crece con un nombre largo", async () => {
    const heightOf = async (patientName: string) => {
      const text = await textOf(await renderReceiptPdf({ ...content(), patientName }, null, null));
      return Number(/\/MediaBox \[0 0 [\d.]+ ([\d.]+)\]/.exec(text)?.[1]);
    };
    expect(await heightOf("Nombre muy largo ".repeat(8))).toBeGreaterThan(await heightOf("Ana"));
  });
});

describe("pdfText", () => {
  it("conserva el español y reemplaza lo que la fuente no tiene", () => {
    expect(pdfText("Ñandú “Ríos”")).toBe('Ñandú "Ríos"');
    expect(pdfText("Peña")).toBe("Peña");
    expect(pdfText("Dvořák 😀")).toBe("Dvorák ?");
    expect(pdfText("S/ 40.00")).toBe("S/ 40.00");
  });
});
