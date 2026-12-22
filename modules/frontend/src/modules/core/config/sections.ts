import type { Role } from "@/store/useSessionStore";
import { PATHS } from "@/routes/paths";

/** Secciones de la zona privada. Cada capacidad nueva agrega la suya al construirse. */
export type SectionId =
  | "home"
  | "patients"
  | "appointments"
  | "cash-register"
  | "branding"
  | "staff"
  | "business-hours"
  | "procedures"
  | "subscription";

/**
 * Política de una sección: dónde vive y quién la ve (`add-app-shell` design.md D1). Sin `roles` =
 * cualquier usuario autenticado. De esta lista derivan el menú (`navItems`, que solo agrega
 * etiqueta e ícono) y el árbol de rutas (`routes/index.tsx`): roles y rutas no se repiten en otro
 * sitio.
 *
 * Ocultar o bloquear en el frontend NO autoriza: cada endpoint restringido lleva su
 * `@PreAuthorize` en el backend.
 */
export interface SectionConfig {
  id: SectionId;
  path: string;
  roles?: readonly Role[];
}

export const sections: readonly SectionConfig[] = [
  { id: "home", path: PATHS.ROOT },
  // Pacientes y todo lo que cuelga de su ficha (Historia, odontograma, consultas).
  { id: "patients", path: PATHS.PATIENTS },
  // La agenda: cualquier miembro agenda y gestiona citas (add-appointments).
  { id: "appointments", path: PATHS.APPOINTMENTS },
  // La caja del día la ve solo el ADMIN; cobrar y ver la cuenta del paciente, cualquier miembro (add-patient-billing).
  { id: "cash-register", path: PATHS.CASH_REGISTER, roles: ["ADMIN"] },
  { id: "branding", path: PATHS.BRANDING, roles: ["ADMIN"] },
  { id: "staff", path: PATHS.STAFF, roles: ["ADMIN"] },
  { id: "business-hours", path: PATHS.BUSINESS_HOURS, roles: ["ADMIN"] },
  // El tarifario lo edita solo el ADMIN; el personal lo consulta al registrar un tratamiento (add-treatments).
  { id: "procedures", path: PATHS.PROCEDURES, roles: ["ADMIN"] },
  // Lo que la clínica paga a Dentdesk; el personal solo ve el aviso de solo lectura (add-subscriptions).
  { id: "subscription", path: PATHS.SUBSCRIPTION, roles: ["ADMIN"] },
];

export function sectionById(id: SectionId): SectionConfig {
  const section = sections.find((s) => s.id === id);
  if (!section) throw new Error(`Sección no declarada: ${id}`);
  return section;
}

/** ¿Puede este rol entrar en la sección (y en todas sus subrutas)? */
export function canAccess(section: SectionConfig, role: Role): boolean {
  return !section.roles || section.roles.includes(role);
}
