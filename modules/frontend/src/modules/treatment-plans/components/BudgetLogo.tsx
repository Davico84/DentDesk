import { useState } from "react";

/**
 * Logo de la clínica en el presupuesto impreso (design.md D4): el propio o nada. No reusa `OrgLogo`, que cae al logo de
 * Dentdesk: en un papel de la clínica, sin logo propio va solo el nombre. Si la imagen no carga, tampoco se muestra.
 */
export function BudgetLogo({ logoUrl }: { logoUrl: string | null }) {
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  if (!logoUrl || logoUrl === failedUrl) return null;
  return (
    <img
      src={logoUrl}
      alt="Logo de la clínica"
      className="h-14 w-auto max-w-40 object-contain"
      onError={() => setFailedUrl(logoUrl)}
    />
  );
}
