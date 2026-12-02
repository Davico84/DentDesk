import { Link, useParams } from "react-router-dom";
import { ArrowLeft } from "lucide-react";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { PageContainer } from "@/modules/core/components/PageContainer";
import { TreatmentPlanPage } from "@/modules/treatment-plans/components/TreatmentPlanPage";
import { patientDetailPath } from "@/routes/paths";

/** Plan de tratamiento del paciente: hoja de composición; la lógica vive en `modules/treatment-plans/`. */
export function TreatmentPlanScreen() {
  const params = useParams();
  const patientId = Number(params.id);

  return (
    <PageContainer>
      <div className="flex items-center gap-2">
        <Link
          to={patientDetailPath(patientId)}
          aria-label="Volver a la ficha del paciente"
          className={buttonVariants({ variant: "ghost", size: "icon" })}
        >
          <ArrowLeft className="size-4" />
        </Link>
        <span className="text-sm text-muted-foreground">Ficha del paciente</span>
      </div>
      <h1 className="text-2xl font-bold tracking-tight">Plan de tratamiento</h1>
      <TreatmentPlanPage patientId={patientId} />
    </PageContainer>
  );
}
