import { Link, useParams } from "react-router-dom";
import { ArrowLeft } from "lucide-react";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { PageContainer } from "@/modules/core/components/PageContainer";
import { TreatmentList } from "@/modules/treatments/components/TreatmentList";
import { patientDetailPath } from "@/routes/paths";

/**
 * Tratamientos realizados de un paciente: hoja de composición (docs/frontend.md §1, §4.6), como las notas de
 * consulta. La lógica vive en `modules/treatments/`.
 */
export function PatientTreatmentsScreen() {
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
      <h1 className="text-2xl font-bold tracking-tight">Tratamientos</h1>
      <TreatmentList patientId={patientId} />
    </PageContainer>
  );
}
