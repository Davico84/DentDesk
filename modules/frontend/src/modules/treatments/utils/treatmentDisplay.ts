import type { TreatmentResponse } from "@/modules/core/services/generated/model";
import type { ToothSurfaceCode } from "@/modules/core/utils/fdiTeeth";

const PEN = new Intl.NumberFormat("es-PE", { style: "currency", currency: "PEN" });

/** Importe en soles: "S/ 80.00". */
export function formatPen(amount: number): string {
  return PEN.format(amount);
}

/** Inicial de cada superficie, como se anota en la clínica. */
export const SURFACE_INITIAL: Record<ToothSurfaceCode, string> = {
  MESIAL: "M",
  DISTAL: "D",
  VESTIBULAR: "V",
  PALATINO: "P",
  LINGUAL: "L",
  OCLUSAL: "O",
  INCISAL: "I",
};

export const SURFACE_NAME: Record<ToothSurfaceCode, string> = {
  MESIAL: "Mesial",
  DISTAL: "Distal",
  VESTIBULAR: "Vestibular",
  PALATINO: "Palatino",
  LINGUAL: "Lingual",
  OCLUSAL: "Oclusal",
  INCISAL: "Incisal",
};

export const LOCATION_KIND_LABEL = {
  GENERAL: "General",
  TOOTH: "Pieza",
  TOOTH_RANGE: "Rango de piezas",
} as const;

/** Ubicación legible: "General", "16 · M O", "14–15–16". */
export function locationLabel(t: Pick<TreatmentResponse, "locationKind" | "teeth" | "surfaces">): string {
  if (t.locationKind === "GENERAL") return "General";
  if (t.locationKind === "TOOTH_RANGE") return t.teeth.join("–");
  const surfaces = t.surfaces.map((s) => SURFACE_INITIAL[s as ToothSurfaceCode]).join(" ");
  return surfaces ? `${t.teeth[0]} · ${surfaces}` : String(t.teeth[0]);
}
