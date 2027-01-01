import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { QueryClientProvider } from "@tanstack/react-query";
import { RouterProvider } from "react-router-dom";
import { router } from "./routes";
import { isPlatformPathname } from "./routes/paths";
import { applyCachedThemeOnBoot } from "./modules/core/theme/brandingCache";
import { createQueryClient } from "./modules/subscriptions/utils/createQueryClient";
import "./styles/globals.css";

// Aplica el tema guardado (o la preferencia del sistema) antes del render.
const savedTheme = localStorage.getItem("theme");
if (savedTheme === "dark" || (!savedTheme && window.matchMedia("(prefers-color-scheme: dark)").matches)) {
  document.documentElement.classList.add("dark");
}

// Pinta la marca de la última organización activa desde cache (se corrige tras el refresh). La consola de
// plataforma usa los colores de Dentdesk, no los de una clínica (add-platform-console D5).
if (!isPlatformPathname(window.location.pathname)) applyCachedThemeOnBoot();

const queryClient = createQueryClient();

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>
  </StrictMode>,
);
