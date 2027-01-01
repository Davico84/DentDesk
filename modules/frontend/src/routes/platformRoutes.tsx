import { Navigate, type RouteObject } from "react-router-dom";
import { PlatformLayout } from "@/layouts/PlatformLayout";
import { RequirePlatformAuth } from "@/modules/platform/components/RequirePlatformAuth";
import { RequirePlatformGuest } from "@/modules/platform/components/RequirePlatformGuest";
import { PlatformLoginScreen } from "@/screens/platform/PlatformLoginScreen";
import { PlatformClinicsScreen } from "@/screens/platform/PlatformClinicsScreen";
import { PlatformClinicDetailScreen } from "@/screens/platform/PlatformClinicDetailScreen";
import { PlatformPlansScreen } from "@/screens/platform/PlatformPlansScreen";
import { PATHS } from "./paths";

/**
 * La consola de plataforma (add-platform-console D5): hermana de la app de la clínica, no hija de `RootLayout`. Tiene
 * su propia sesión, su login en `/platform/login` (al que nada enlaza) y su propio marco, sin la marca de una clínica.
 */
export const platformRoutes: RouteObject[] = [
  {
    element: <RequirePlatformGuest />,
    children: [{ path: PATHS.PLATFORM_LOGIN, element: <PlatformLoginScreen /> }],
  },
  {
    element: <RequirePlatformAuth />,
    children: [
      {
        element: <PlatformLayout />,
        children: [
          { path: PATHS.PLATFORM, element: <Navigate to={PATHS.PLATFORM_CLINICS} replace /> },
          { path: PATHS.PLATFORM_CLINICS, element: <PlatformClinicsScreen /> },
          { path: PATHS.PLATFORM_CLINIC_DETAIL, element: <PlatformClinicDetailScreen /> },
          { path: PATHS.PLATFORM_PLANS, element: <PlatformPlansScreen /> },
        ],
      },
    ],
  },
];
