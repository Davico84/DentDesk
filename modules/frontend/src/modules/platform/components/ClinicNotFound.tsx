import { Link } from "react-router-dom";
import { SearchX } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { PATHS } from "@/routes/paths";

/** La clínica del enlace no existe. */
export function ClinicNotFound() {
  return (
    <DataState
      icon={SearchX}
      variant="muted"
      title="No encontramos esa clínica"
      description="Puede que el enlace esté mal. Vuelve a la lista para buscarla."
      action={
        <Link to={PATHS.PLATFORM_CLINICS} className={buttonVariants({ variant: "outline" })}>
          Volver a las clínicas
        </Link>
      }
    />
  );
}
