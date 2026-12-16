import { useState } from "react";
import { Link } from "react-router-dom";
import { ArrowLeft, Plus, Wallet } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { PageContainer } from "@/modules/core/components/PageContainer";
import type { PaymentResponse } from "@/modules/core/services/generated/model";
import { Button } from "@/modules/core/ui/button";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { getApiProblem } from "@/modules/core/utils/apiError";
import { PatientNotFound } from "@/modules/patients/components/PatientNotFound";
import { usePatient } from "@/modules/patients/hooks/usePatientsApi";
import { TreatmentsListError } from "@/modules/treatments/components/TreatmentsListError";
import { TreatmentsListSkeleton } from "@/modules/treatments/components/TreatmentsListSkeleton";
import { patientDetailPath } from "@/routes/paths";
import { usePatientAccount } from "../hooks/usePatientBillingApi";
import { accountMovements } from "../utils/billingDisplay";
import { AccountBalance } from "./AccountBalance";
import { AnnulPaymentDialog } from "./AnnulPaymentDialog";
import { ChargeRow } from "./ChargeRow";
import { PaymentRow } from "./PaymentRow";
import { ReceiptDialog } from "./ReceiptDialog";
import { RegisterPaymentDialog } from "./RegisterPaymentDialog";

type OpenDialog =
  | { kind: "register" }
  | { kind: "annul"; payment: PaymentResponse }
  | { kind: "receipt"; payment: PaymentResponse };

/**
 * Cuenta de un paciente (add-patient-billing): saldo, cargos y pagos en una sola lista, registrar y anular pagos y
 * emitir sus constancias. Dato administrativo: la ve cualquier miembro, tenga o no capacidad clínica.
 *
 * Cada diálogo se monta al abrirse: así el de registrar estrena su identificador de solicitud en cada apertura.
 */
export function PatientAccount({ patientId }: { patientId: number }) {
  const account = usePatientAccount(patientId);
  const patient = usePatient(patientId);
  const [dialog, setDialog] = useState<OpenDialog | null>(null);
  const close = () => setDialog(null);

  if ([account.error, patient.error].some((error) => getApiProblem(error)?.status === 404)) return <PatientNotFound />;

  const movements = account.data ? accountMovements(account.data) : [];
  const ready = account.data !== undefined && patient.data !== undefined;
  const failed = !ready && (account.isError || patient.isError);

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
      <div>
        <h1 className="text-2xl font-bold tracking-tight">Cuenta</h1>
        {patient.data ? <p className="mt-1 text-sm text-muted-foreground">{patient.data.fullName}</p> : null}
      </div>

      {ready ? (
        <section
          aria-label="Resumen de la cuenta"
          className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border bg-card p-5 shadow-xs"
        >
          <AccountBalance balance={account.data.balance} />
          <Button size="lg" onClick={() => setDialog({ kind: "register" })}>
            <Plus className="mr-2 size-4" aria-hidden="true" />
            Registrar pago
          </Button>
        </section>
      ) : null}

      <div className="overflow-hidden rounded-2xl border bg-card shadow-xs">
        {failed ? (
          <TreatmentsListError what="la cuenta" />
        ) : !ready ? (
          <TreatmentsListSkeleton />
        ) : movements.length === 0 ? (
          <DataState
            icon={Wallet}
            title="Sin movimientos"
            description="Los tratamientos que se realicen y los pagos que registres aparecerán aquí."
          />
        ) : (
          <ul className="divide-y" aria-label="Movimientos de la cuenta">
            {movements.map((movement, index) =>
              movement.kind === "PAYMENT" ? (
                <PaymentRow
                  key={`payment-${movement.payment.id}`}
                  payment={movement.payment}
                  onReceipt={() => setDialog({ kind: "receipt", payment: movement.payment })}
                  onAnnul={() => setDialog({ kind: "annul", payment: movement.payment })}
                />
              ) : (
                // El cargo no trae id a propósito (ADR-0023) y la fila no tiene estado: la posición basta.
                <ChargeRow key={`charge-${index}`} charge={movement.charge} />
              ),
            )}
          </ul>
        )}
      </div>

      {ready && dialog?.kind === "register" ? (
        <RegisterPaymentDialog
          patientId={patientId}
          balance={account.data.balance}
          onRegistered={(payment) => setDialog({ kind: "receipt", payment })}
          onClose={close}
        />
      ) : null}
      {dialog?.kind === "annul" ? (
        <AnnulPaymentDialog patientId={patientId} payment={dialog.payment} onClose={close} />
      ) : null}
      {ready && dialog?.kind === "receipt" ? (
        <ReceiptDialog patient={patient.data} payment={dialog.payment} onClose={close} />
      ) : null}
    </PageContainer>
  );
}
