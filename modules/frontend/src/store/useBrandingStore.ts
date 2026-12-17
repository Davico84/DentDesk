import { create } from "zustand";
import { createSelectors } from "./createSelectors";

/**
 * Estado de la marca de la organización activa que consume la UI (el logo y el aviso de
 * contraste del editor). Los colores de la pantalla no viven aquí: se aplican como variables CSS vía
 * {@link import("@/modules/core/theme/ThemeManager").ThemeManager}. `brandColor` es el color elegido tal cual, para
 * lo que se dibuja fuera de la pantalla (el PDF de la constancia); `null` si la clínica no eligió marca.
 */
interface BrandingState {
  logoUrl: string | null;
  contrastWarning: boolean;
  brandColor: string | null;
  setBranding: (logoUrl: string | null, contrastWarning: boolean, brandColor?: string | null) => void;
  clear: () => void;
}

const useBrandingStoreBase = create<BrandingState>((set) => ({
  logoUrl: null,
  contrastWarning: false,
  brandColor: null,
  setBranding: (logoUrl, contrastWarning, brandColor = null) => set({ logoUrl, contrastWarning, brandColor }),
  clear: () => set({ logoUrl: null, contrastWarning: false, brandColor: null }),
}));

export const useBrandingStore = createSelectors(useBrandingStoreBase);
