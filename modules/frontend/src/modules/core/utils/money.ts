const PEN = new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" });

/** Importe en soles: "S/ 80.00". Primitivo genérico de `core`. */
export function formatPen(amount: number): string {
  return PEN.format(amount);
}
