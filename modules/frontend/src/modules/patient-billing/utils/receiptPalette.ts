/** Colores de la constancia en PDF: es papel, igual en claro y en oscuro, y un PDF no lee los tokens de `globals.css`. */
export const RECEIPT_PALETTE = {
  ink: "#19191e",
  gray: "#5f5f69",
  line: "#d7d7d7",
  annulled: "#c80000",
  onBrand: "#ffffff",
  /** Color del producto, para la clínica que no eligió marca. */
  defaultBrand: "#7f1aa6",
} as const;
