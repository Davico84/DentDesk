import { Link } from "react-router-dom";
import { ShieldAlert } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { PROFILE_CREDENTIAL } from "@/routes/paths";

const REASON: Record<string, string> = {
  NO_CREDENTIAL: "Para ver el plan de tratamiento, declara tu credencial profesional.",
  EXPIRED: "Tu habilitación venció: renueva tu credencial profesional para ver el plan de tratamiento.",
  REVOKED: "La clínica retiró tu capacidad clínica: no puedes ver el plan de tratamiento.",
  INACTIVE_MEMBERSHIP: "Tu cuenta está inactiva en esta clínica: no puedes ver el plan de tratamiento.",
};

/** El plan es dato clínico (ADR-0016 D3): sin capacidad clínica se dice que no hay acceso y por qué. */
export function PlanAccessDenied({ reason }: { reason?: string }) {
  const canFixItself = reason === "NO_CREDENTIAL" || reason === "EXPIRED";
  return (
    <DataState
      icon={ShieldAlert}
      variant="destructive"
      title="Sin acceso al plan de tratamiento"
      description={(reason && REASON[reason]) || "Ver el plan exige capacidad clínica en esta clínica."}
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
