/** Claves de React Query de la consola. Todas cuelgan de `["platform"]`: el logout las suelta juntas. */
export const PLATFORM_KEYS = {
  all: ["platform"] as const,
  clinics: () => [...PLATFORM_KEYS.all, "clinics"] as const,
  clinic: (organizationId: number) => [...PLATFORM_KEYS.all, "clinics", organizationId] as const,
  plans: () => [...PLATFORM_KEYS.all, "plans"] as const,
};
