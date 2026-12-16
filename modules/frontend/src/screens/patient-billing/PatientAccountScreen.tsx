import { useParams } from "react-router-dom";
import { PatientAccount } from "@/modules/patient-billing/components/PatientAccount";

/** Cuenta de un paciente: hoja de composición; la lógica vive en `modules/patient-billing`. */
export function PatientAccountScreen() {
  const params = useParams();
  const patientId = Number(params.id);
  // La clave descarta los diálogos abiertos al pasar de un paciente a otro sin salir de la ruta.
  return <PatientAccount key={patientId} patientId={patientId} />;
}
