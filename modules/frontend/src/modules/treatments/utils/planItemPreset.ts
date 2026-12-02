import type { LocationKind } from "../schemas/treatment";

/**
 * Lo que un ítem de un plan aceptado precarga en el registro de su tratamiento (add-treatment-plans design.md D4). Vive
 * en `treatments` para que el módulo de planes pueda pasárselo sin que `treatments` dependa de `treatment-plans`.
 */
export interface PlanItemPreset {
  id: number;
  procedureId: number;
  procedureName: string;
  locationKind: LocationKind;
  teeth: number[];
  surfaces: string[];
  price: number;
}
