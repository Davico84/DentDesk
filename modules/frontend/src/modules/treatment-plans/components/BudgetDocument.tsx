import type { PatientResponse, TreatmentPlanResponse } from "@/modules/core/services/generated/model";
import { ageLabel, documentLabel } from "@/modules/patients/components/patientDisplay";
import { guardianRelationshipOptions, labelOf } from "@/modules/patients/components/patientOptions";
import { isMinor } from "@/modules/patients/schemas/patient";
import { formatPen } from "@/modules/core/utils/money";
import { locationLabel } from "@/modules/treatments/utils/treatmentDisplay";
import { BUDGET_FOOTNOTE, budgetNumber, instantDateLabel } from "../utils/budgetDisplay";
import { PLAN_STATUS } from "../utils/planDisplay";
import { BudgetLogo } from "./BudgetLogo";
import { BudgetSignatures } from "./BudgetSignatures";

/**
 * El presupuesto de un plan como documento para imprimir y firmar a mano (update-treatment-plans-printable-budget).
 * Lleva solo el presupuesto: ni avance, ni realizado, ni saldo (eso es `patient-billing`). Imprime el bloque 1, el
 * único que existe hoy; con adendas cada bloque se imprimirá con este mismo componente.
 *
 * Colores fijos neutros (negro, blanco, grises) a propósito y no los tokens de marca: el papel no se tematiza, debe
 * salir igual en modo oscuro, con cualquier preset y en blanco y negro (design.md D5).
 */
export function BudgetDocument({
  organizationName,
  logoUrl,
  patient,
  plan,
}: {
  organizationName: string;
  logoUrl: string | null;
  patient: PatientResponse;
  plan: TreatmentPlanResponse;
}) {
  const block = plan.blocks[0];
  const minor = isMinor(patient.birthDate ?? "");
  const accepted = Boolean(block.acceptedAt);
  const closed = plan.status === "FINALIZADO" || plan.status === "ABANDONADO";
  const age = ageLabel(patient.birthDate ?? "");
  const document = documentLabel(patient);

  return (
    <article
      aria-label="Presupuesto"
      className="mx-auto w-full max-w-[210mm] bg-white p-10 text-black shadow-sm print:max-w-none print:p-0 print:shadow-none"
    >
      <header className="flex items-center justify-between gap-6 border-b border-black pb-4">
        <div className="flex items-center gap-4">
          <BudgetLogo logoUrl={logoUrl} />
          <span className="text-xl font-semibold">{organizationName}</span>
        </div>
        <div className="text-right">
          <h1 className="text-lg font-bold uppercase tracking-wide">Presupuesto</h1>
          <p className="text-sm">{budgetNumber(plan, block.number)}</p>
        </div>
      </header>

      <section aria-label="Paciente" className="mt-6 grid grid-cols-2 gap-x-8 gap-y-1 text-sm">
        <p>
          <span className="text-neutral-600">Paciente: </span>
          <span className="font-medium">{patient.fullName}</span>
        </p>
        <p>
          <span className="text-neutral-600">Presentado el </span>
          {instantDateLabel(block.presentedAt)}
        </p>
        {document ? (
          <p>
            <span className="text-neutral-600">Documento: </span>
            {document}
          </p>
        ) : null}
        {age ? (
          <p>
            <span className="text-neutral-600">Edad: </span>
            {age}
          </p>
        ) : null}
        {minor && patient.guardianName ? (
          <p className="col-span-2">
            <span className="text-neutral-600">Tutor: </span>
            {patient.guardianName}
            {patient.guardianRelationship ? ` (${labelOf(guardianRelationshipOptions, patient.guardianRelationship)})` : ""}
            {patient.guardianDocument ? ` · Documento ${patient.guardianDocument}` : ""}
          </p>
        ) : null}
      </section>

      {accepted || closed ? (
        <section aria-label="Estado del presupuesto" className="mt-4 flex flex-wrap gap-x-8 gap-y-1 text-sm">
          {closed ? (
            <p>
              <span className="text-neutral-600">Estado del plan: </span>
              <span className="font-semibold">{PLAN_STATUS[plan.status].label}</span>
            </p>
          ) : null}
          {accepted ? (
            <>
              <p>
                <span className="text-neutral-600">Aceptado el </span>
                {instantDateLabel(block.acceptedAt)}
              </p>
              {block.approvedAmount !== undefined && block.approvedAmount !== null ? (
                <p>
                  <span className="text-neutral-600">Monto aprobado: </span>
                  <span className="font-semibold tabular-nums">{formatPen(block.approvedAmount)}</span>
                </p>
              ) : null}
            </>
          ) : null}
        </section>
      ) : null}

      <table className="mt-6 w-full border-collapse text-sm">
        <thead>
          <tr className="border-b border-black text-left">
            <th scope="col" className="py-2 pr-3 font-semibold">
              Procedimiento
            </th>
            <th scope="col" className="py-2 pr-3 font-semibold">
              Código
            </th>
            <th scope="col" className="py-2 pr-3 font-semibold">
              Ubicación
            </th>
            <th scope="col" className="py-2 text-right font-semibold">
              Precio
            </th>
          </tr>
        </thead>
        <tbody>
          {block.items.map((item) => (
            <tr key={item.id} className="break-inside-avoid border-b border-neutral-300">
              <td className="py-2 pr-3">{item.procedureName}</td>
              <td className="py-2 pr-3">{item.procedureCode ?? "—"}</td>
              <td className="py-2 pr-3">{locationLabel(item)}</td>
              <td className="py-2 text-right tabular-nums">{formatPen(item.price)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <td colSpan={3} className="pt-3 text-right font-semibold">
              Total
            </td>
            <td className="pt-3 text-right font-bold tabular-nums">{formatPen(block.total)}</td>
          </tr>
        </tfoot>
      </table>

      <p className="mt-6 text-xs text-neutral-600">{BUDGET_FOOTNOTE}</p>

      <BudgetSignatures minor={minor} signer={accepted ? block.signer : undefined} />
    </article>
  );
}
