import { useState } from "react";
import { Wallet } from "lucide-react";
import { DataState } from "@/modules/core/components/DataState";
import { PageContainer } from "@/modules/core/components/PageContainer";
import { Input } from "@/modules/core/ui/input";
import { Label } from "@/modules/core/ui/label";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { TreatmentsListError } from "@/modules/treatments/components/TreatmentsListError";
import { TreatmentsListSkeleton } from "@/modules/treatments/components/TreatmentsListSkeleton";
import { useCashRegister } from "../hooks/usePatientBillingApi";
import { cashDateSchema } from "../schemas/payment";
import { CashPaymentRow } from "./CashPaymentRow";
import { CashTotals } from "./CashTotals";

/**
 * Caja del día (solo ADMIN, add-patient-billing D5): los pagos registrados en una fecha y sus totales. Las anulaciones
 * hechas ese día de pagos anteriores van aparte, sin restarse: explican por qué bajó la caja de otro día.
 */
export function CashRegister() {
  const [date, setDate] = useState(clinicToday);
  const parsed = cashDateSchema.safeParse(date);
  const dateError = parsed.success ? "" : parsed.error.issues[0].message;
  const { data, isError } = useCashRegister(parsed.success ? parsed.data : null);

  return (
    <PageContainer>
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Caja</h1>
          <p className="mt-1 text-sm text-muted-foreground">Los pagos registrados en un día y sus totales.</p>
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="cash-date">Fecha</Label>
          <Input
            id="cash-date"
            type="date"
            className="h-11 w-44 rounded-xl"
            value={date}
            max={clinicToday()}
            onChange={(event) => setDate(event.target.value)}
            aria-invalid={dateError ? true : undefined}
            aria-describedby={dateError ? "cash-date-error" : undefined}
          />
          {dateError ? (
            <p id="cash-date-error" role="alert" className="text-sm text-destructive">
              {dateError}
            </p>
          ) : null}
        </div>
      </header>

      {dateError ? null : data ? (
        <>
          <CashTotals register={data} />
          <div className="overflow-hidden rounded-2xl border bg-card shadow-xs">
            {data.payments.length === 0 ? (
              <DataState icon={Wallet} title="Sin pagos" description="Ese día no se registró ningún pago." />
            ) : (
              <ul className="divide-y" aria-label="Pagos del día">
                {data.payments.map((payment) => (
                  <CashPaymentRow key={payment.id} payment={payment} />
                ))}
              </ul>
            )}
          </div>
          {data.previousDayAnnulments.length > 0 ? (
            <section className="flex flex-col gap-3">
              <div>
                <h2 id="previous-annulments" className="text-base font-semibold">
                  Anulaciones de días anteriores
                </h2>
                <p className="text-sm text-muted-foreground">
                  Se anularon este día y no se restan de su total: bajan la caja del día en que se pagaron.
                </p>
              </div>
              <ul className="divide-y overflow-hidden rounded-2xl border bg-card shadow-xs" aria-labelledby="previous-annulments">
                {data.previousDayAnnulments.map((payment) => (
                  <CashPaymentRow key={payment.id} payment={payment} showDate />
                ))}
              </ul>
            </section>
          ) : null}
        </>
      ) : (
        <div className="overflow-hidden rounded-2xl border bg-card shadow-xs">
          {isError ? <TreatmentsListError what="la caja" /> : <TreatmentsListSkeleton />}
        </div>
      )}
    </PageContainer>
  );
}
