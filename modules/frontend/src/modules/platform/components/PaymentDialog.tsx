import { useEffect, useState } from "react";
import { useForm, useWatch } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import { Button } from "@/modules/core/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/modules/core/ui/dialog";
import { FormField, SelectField } from "@/modules/core/ui/form-field";
import { applyServerFieldErrors, getApiProblem, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { usePlans, useRegisterPayment } from "../hooks/usePlatformApi";
import { useRequestId } from "../hooks/useRequestId";
import { paymentSchema, type PaymentValues } from "../schemas/platform";
import { REQUEST_REUSED } from "../utils/platformErrors";
import { CoverageResult } from "./CoverageResult";
import { PaymentConfirmation } from "./PaymentConfirmation";

export interface ClinicRef {
  organizationId: number;
  name: string;
  slug: string;
}

/**
 * Registrar un pago, solo desde el detalle de la clínica (spec platform-console). Dos pasos: el formulario y la
 * confirmación, que repite clínica, `slug`, monto, meses y número de operación. Al guardar muestra qué fechas cubrió.
 * Un reintento con los mismos datos lleva el mismo `requestId` y no duplica el pago (design.md D7).
 */
export function PaymentDialog({
  clinic,
  open,
  onOpenChange,
}: {
  clinic: ClinicRef;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const plans = usePlans();
  const payment = useRegisterPayment(clinic.organizationId);
  const requestId = useRequestId();
  const [confirming, setConfirming] = useState<PaymentValues | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const offered = (plans.data ?? []).filter((plan) => plan.active);
  const {
    register,
    handleSubmit,
    reset,
    setError,
    setValue,
    control,
    formState: { errors, dirtyFields },
  } = useForm<PaymentValues>({
    resolver: zodResolver(paymentSchema),
    mode: "onTouched",
    defaultValues: {
      planCode: "",
      amount: "",
      months: 1,
      transferredOn: clinicToday(),
      operationNumber: "",
    },
  });

  // Con un solo plan ofrecido, va elegido.
  const onlyPlan = offered.length === 1 ? offered[0].code : null;
  useEffect(() => {
    if (open && onlyPlan) setValue("planCode", onlyPlan);
  }, [open, onlyPlan, setValue]);

  // El monto se precarga con precio de lista × meses mientras nadie lo haya tocado: lo cobrado puede diferir (D8).
  const planCode = useWatch({ control, name: "planCode" });
  const months = useWatch({ control, name: "months" });
  const listPrice = offered.find((plan) => plan.code === planCode)?.listPrice;
  // `open` también: al reabrir tras un registro, el formulario vuelve vacío y hay que precargar de nuevo.
  useEffect(() => {
    if (!open || dirtyFields.amount || listPrice == null || !Number.isInteger(months) || months < 1) return;
    setValue("amount", (listPrice * months).toFixed(2), { shouldValidate: false });
  }, [open, listPrice, months, dirtyFields.amount, setValue]);

  const close = (next: boolean) => {
    if (!next) {
      reset();
      payment.reset();
      requestId.reset();
      setConfirming(null);
      setFailure(null);
    }
    onOpenChange(next);
  };

  const confirm = () => {
    if (!confirming) return;
    setFailure(null);
    payment.mutate(
      { ...confirming, amount: Number(confirming.amount), requestId: requestId.idFor(confirming) },
      {
        onSuccess: () => requestId.reset(),
        onError: (error) => {
          if (getApiProblem(error)?.type === REQUEST_REUSED) {
            requestId.reset();
            setFailure("Ese registro ya se usó con otros datos. Revisa el pago y vuelve a confirmar.");
          } else if (applyServerFieldErrors(error, setError)) {
            setConfirming(null); // el error va junto a su campo, en el formulario
          } else {
            setFailure(`${getUserFriendlyError(error)} Si reintentas con los mismos datos, no se duplica.`);
          }
        },
      },
    );
  };

  const planName = offered.find((plan) => plan.code === confirming?.planCode)?.name ?? confirming?.planCode ?? "";

  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent className="sm:max-w-md">
        {payment.data ? (
          <CoverageResult
            title="Pago registrado"
            clinicName={clinic.name}
            period={payment.data}
            onDone={() => close(false)}
          />
        ) : confirming ? (
          <div className="flex flex-col gap-4">
            <DialogHeader>
              <DialogTitle>¿Registrar este pago?</DialogTitle>
              <DialogDescription>
                Revisa la clínica antes de confirmar. Un pago mal registrado se anula, no se edita.
              </DialogDescription>
            </DialogHeader>
            <PaymentConfirmation
              clinicName={clinic.name}
              slug={clinic.slug}
              amount={Number(confirming.amount)}
              months={confirming.months}
              planName={planName}
              operationNumber={confirming.operationNumber}
              transferredOn={confirming.transferredOn}
            />
            {failure ? (
              <p role="alert" className="text-sm text-destructive">
                {failure}
              </p>
            ) : null}
            <DialogFooter className="gap-2 sm:gap-2">
              <Button variant="ghost" onClick={() => setConfirming(null)} disabled={payment.isPending}>
                Volver y corregir
              </Button>
              <Button onClick={confirm} disabled={payment.isPending}>
                {payment.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
                {failure ? "Reintentar" : "Registrar pago"}
              </Button>
            </DialogFooter>
          </div>
        ) : (
          <form
            onSubmit={handleSubmit((values) => {
              setFailure(null);
              setConfirming(values);
            })}
            noValidate
            className="flex flex-col gap-4"
          >
            <DialogHeader>
              <DialogTitle>Registrar pago</DialogTitle>
              <DialogDescription>
                De {clinic.name}. Regístralo cuando la transferencia ya esté en la cuenta.
              </DialogDescription>
            </DialogHeader>
            <div className="grid gap-4 sm:grid-cols-2">
              <SelectField
                label="Plan"
                name="planCode"
                register={register}
                error={errors.planCode}
                options={offered.map((plan) => ({ value: plan.code, label: plan.name }))}
                placeholder="Elige el plan"
                required
              />
              <FormField
                label="Meses"
                name="months"
                type="number"
                inputMode="numeric"
                register={register}
                error={errors.months}
                valueAsNumber
                required
              />
              <FormField
                label="Monto total (S/)"
                name="amount"
                inputMode="decimal"
                register={register}
                error={errors.amount}
                hint={listPrice == null ? "Este plan todavía no tiene precio de lista." : undefined}
                required
              />
              <FormField
                label="Fecha de la transferencia"
                name="transferredOn"
                type="date"
                register={register}
                error={errors.transferredOn}
                required
              />
              <FormField
                label="N.º de operación"
                name="operationNumber"
                register={register}
                error={errors.operationNumber}
                maxLength={60}
                wide
                required
              />
            </div>
            <DialogFooter className="gap-2 sm:gap-2">
              <Button type="button" variant="ghost" onClick={() => close(false)}>
                Cancelar
              </Button>
              <Button type="submit">Revisar pago</Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
