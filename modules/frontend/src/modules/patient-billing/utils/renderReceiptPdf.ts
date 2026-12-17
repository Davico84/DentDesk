import type { jsPDF } from "jspdf";
import type { ReceiptContent } from "./receiptContent";
import type { ReceiptLogo } from "./receiptLogo";
import { RECEIPT_PALETTE } from "./receiptPalette";

const WIDTH = 148; // ancho de una A5
const MARGIN = 14;
const RIGHT = WIDTH - MARGIN;
const PADDING = 6;
const LOGO_MAX = { width: 34, height: 16 };
const { ink: INK, gray: GRAY, line: LINE, annulled: ANNULLED, onBrand: ON_BRAND, defaultBrand: DEFAULT_BRAND } = RECEIPT_PALETTE;

/**
 * Texto que las fuentes estándar del PDF pueden escribir (Latin-1: tildes y ñ incluidas). Un solo carácter de fuera
 * vuelve ilegible toda la línea, así que se reemplaza por su letra base o por "?".
 */
export function pdfText(text: string): string {
  return Array.from(text.normalize("NFC").replace(/[‘’]/g, "'").replace(/[“”]/g, '"').replace(/[–—]/g, "-"))
    .map((char) => {
      if (char.charCodeAt(0) <= 0xff && char.length === 1) return char;
      const base = char.normalize("NFD")[0];
      return base.charCodeAt(0) <= 0xff ? base : "?";
    })
    .join("")
    .replace(/\u00a0/g, " ");
}

interface TextStyle {
  size: number;
  bold?: boolean;
  color?: string;
  align?: "left" | "center" | "right";
  /** Ancho al que se parte en líneas; sin él, una sola. */
  maxWidth?: number;
}

/** Escribe el texto y devuelve cuánto baja la última línea respecto de la primera. */
function write(doc: jsPDF, text: string, x: number, y: number, style: TextStyle): number {
  const { size, bold = false, color = INK, align = "left", maxWidth } = style;
  doc.setFont("helvetica", bold ? "bold" : "normal").setFontSize(size).setTextColor(color);
  const safe = pdfText(text);
  const lines = maxWidth ? (doc.splitTextToSize(safe, maxWidth) as string[]) : [safe];
  const lineHeight = size * 0.42;
  lines.forEach((line, index) => doc.text(line, x, y + index * lineHeight, { align }));
  return (lines.length - 1) * lineHeight;
}

/** Con `opacity`, para el fondo del recuadro y el sello. */
function withOpacity(doc: jsPDF, opacity: number, draw: () => void) {
  doc.saveGraphicsState();
  doc.setGState(doc.GState({ opacity }));
  draw();
  doc.restoreGraphicsState();
}

/** El logo o, si no hay o está dañado, la inicial de la clínica. Devuelve dónde empieza el nombre. */
function drawLogo(doc: jsPDF, content: ReceiptContent, logo: ReceiptLogo | null, color: string): number {
  if (logo) {
    try {
      const { width, height } = doc.getImageProperties(logo.dataUrl);
      const scale = Math.min(LOGO_MAX.width / width, LOGO_MAX.height / height);
      const top = 12 + (LOGO_MAX.height - height * scale) / 2;
      doc.addImage(logo.dataUrl, logo.format, MARGIN, top, width * scale, height * scale);
      return MARGIN + width * scale + 4;
    } catch {
      // Imagen dañada: la constancia sale con la inicial.
    }
  }
  const initial = pdfText(content.clinicName).trim().charAt(0).toUpperCase();
  if (!initial) return MARGIN;
  doc.setFillColor(color).roundedRect(MARGIN, 13, 13, 13, 3, 3, "F");
  write(doc, initial, MARGIN + 6.5, 21.8, { size: 18, bold: true, color: ON_BRAND, align: "center" });
  return MARGIN + 17;
}

/** Dibuja la constancia y devuelve el alto que ocupa. */
function draw(doc: jsPDF, content: ReceiptContent, logo: ReceiptLogo | null, color: string): number {
  doc.setFillColor(color).rect(0, 0, WIDTH, 4, "F");

  const nameLeft = drawLogo(doc, content, logo, color);
  const nameExtra = write(doc, content.clinicName, nameLeft, 21.5, { size: 16, bold: true, maxWidth: RIGHT - nameLeft - 40 });
  write(doc, "CONSTANCIA DE PAGO", RIGHT, 18, { size: 9, bold: true, color: GRAY, align: "right" });
  write(doc, content.number, RIGHT, 25, { size: 14, bold: true, align: "right" });

  // Recuadro del monto: se mide antes de pintar el fondo, que va debajo del texto.
  const boxTop = 34 + nameExtra;
  const inner = { left: MARGIN + PADDING, right: RIGHT - PADDING };
  doc.setFont("helvetica", "bold").setFontSize(24);
  const patientWidth = inner.right - inner.left - doc.getTextWidth(pdfText(content.amount)) - 6;
  doc.setFontSize(13);
  const patientExtra = ((doc.splitTextToSize(pdfText(content.patientName), patientWidth) as string[]).length - 1) * 13 * 0.42;
  doc.setFont("helvetica", "normal").setFontSize(9);
  const words = `Son: ${content.amountInWords}`;
  const wordsWidth = inner.right - inner.left;
  const wordsExtra = ((doc.splitTextToSize(pdfText(words), wordsWidth) as string[]).length - 1) * 9 * 0.42;
  const boxHeight = 30 + patientExtra + wordsExtra;
  withOpacity(doc, 0.08, () => doc.setFillColor(color).roundedRect(MARGIN, boxTop, RIGHT - MARGIN, boxHeight, 3, 3, "F"));
  write(doc, "Paciente", inner.left, boxTop + 8, { size: 9, color: GRAY });
  write(doc, content.patientName, inner.left, boxTop + 14.5, { size: 13, bold: true, maxWidth: patientWidth });
  write(doc, "Monto recibido", inner.right, boxTop + 8, { size: 9, color: GRAY, align: "right" });
  write(doc, content.amount, inner.right, boxTop + 17.5, { size: 24, bold: true, color, align: "right" });
  write(doc, words, inner.left, boxTop + 25 + patientExtra, { size: 9, color: GRAY, maxWidth: wordsWidth });

  // Datos en dos columnas; cada par de filas baja lo que ocupe el más largo.
  const column = (RIGHT - MARGIN) / 2;
  let y = boxTop + boxHeight + 10;
  for (let i = 0; i < content.details.length; i += 2) {
    const extras = content.details.slice(i, i + 2).map(({ label, value }, index) => {
      const x = MARGIN + index * column;
      write(doc, label, x, y, { size: 9, color: GRAY });
      return write(doc, value, x, y + 5.5, { size: 11, bold: true, maxWidth: column - 6 });
    });
    y += 14 + Math.max(...extras);
  }

  y -= 2;
  doc.setDrawColor(LINE).line(MARGIN, y, RIGHT, y);
  write(doc, content.balance.label, MARGIN, y + 8, { size: 10 });
  write(doc, content.balance.value, RIGHT, y + 8, { size: 12, bold: true, align: "right" });
  doc.line(MARGIN, y + 13, RIGHT, y + 13);

  y += write(doc, content.disclaimer, WIDTH / 2, y + 22, { size: 8.5, color: GRAY, align: "center", maxWidth: RIGHT - MARGIN });
  if (!content.annulled) write(doc, "Gracias por su confianza", WIDTH / 2, y + 28, { size: 9, bold: true, align: "center" });
  const height = y + 38;

  if (content.annulled) {
    withOpacity(doc, 0.25, () => {
      const angle = 28;
      const radians = (angle * Math.PI) / 180;
      doc.setFont("helvetica", "bold").setFontSize(64).setTextColor(ANNULLED);
      const half = doc.getTextWidth("ANULADO") / 2;
      doc.text("ANULADO", WIDTH / 2 - half * Math.cos(radians) + 4, height / 2 + half * Math.sin(radians) + 8, { angle });
    });
  }
  return height;
}

/**
 * Dibuja la constancia con el color y el logo de la clínica, en una hoja del ancho de una A5 y del alto del contenido.
 * `jspdf` se carga recién aquí: pesa y solo lo usa quien emite una constancia (add-patient-billing D6). El papel es siempre
 * claro, también en modo oscuro.
 */
export async function renderReceiptPdf(
  content: ReceiptContent,
  logo: ReceiptLogo | null,
  brandColor: string | null,
): Promise<File> {
  const { jsPDF } = await import("jspdf");
  const color = brandColor ?? DEFAULT_BRAND;
  // Primera pasada en una hoja larga, solo para medir el alto.
  const height = draw(new jsPDF({ unit: "mm", format: [WIDTH, 600] }), content, logo, color);
  const doc = new jsPDF({ unit: "mm", format: [WIDTH, height], orientation: height >= WIDTH ? "portrait" : "landscape" });
  draw(doc, content, logo, color);
  return new File([doc.output("arraybuffer")], content.fileName, { type: "application/pdf" });
}
