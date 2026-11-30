import { Link } from "react-router-dom";
import { ShieldAlert } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { PROFILE_CREDENTIAL } from "@/routes/paths";

const REASON: Record<string, string> = {
  NO_CREDENTIAL: "Para ver los tratamientos, declara tu credencial profesional.",
  EXPIRED: "Tu habilitación venció: renueva tu credencial profesional para ver los tratamientos.",
  REVOKED: "La clínica retiró tu capacidad clínica: no puedes ver los tratamientos.",
  INACTIVE_MEMBERSHIP: "Tu cuenta está inactiva en esta clínica: no puedes ver los tratamientos.",
};

/**
 * Los tratamientos son dato clínico (ADR-0016 D3): sin capacidad clínica se dice que no hay acceso y por qué, nunca se
 * muestra una lista vacía que parezca "sin tratamientos". Con credencial por declarar o renovar, ofrece el enlace.
 */
export function TreatmentsAccessDenied({ reason }: { reason?: string }) {
  const canFixItself = reason === "NO_CREDENTIAL" || reason === "EXPIRED";
  return (
    <DataState
      icon={ShieldAlert}
      variant="destructive"
      title="Sin acceso a los tratamientos"
      description={(reason && REASON[reason]) || "Ver los tratamientos exige capacidad clínica en esta clínica."}
      action={
        canFixItself ? (
          <Link to={PROFILE_CREDENTIAL} className={buttonVariants({ variant: "outline", size: "sm" })}>
            {reason === "EXPIRED" ? "Renovar credencial" : "Declarar credencial"}
          </Link>
        ) : undefined
      }
    />
  );
}
