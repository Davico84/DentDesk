import { useState } from "react";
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
import type { PaymentResponse, RegisterPaymentRequestMethod } from "@/modules/core/services/generated/model";
import { applyServerFieldErrors, getApiProblem, getFieldErrors, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { randomUuid } from "@/modules/core/utils/randomUuid";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { useRegisterPayment } from "../hooks/usePatientBillingApi";
import { parseAmount, registerPaymentSchema, type RegisterPaymentValues } from "../schemas/payment";
import { balanceAfterPayment, methodOptions } from "../utils/billingDisplay";
import { AccountBalance } from "./AccountBalance";

const REQUEST_REUSED = "/errors/payment-request-reused";
const REUSED_MESSAGE =
  "Este pago ya se había enviado con otros datos. Cierra y revisa si figura en la cuenta; si no está, regístralo de nuevo.";

/**
 * Registrar un pago a cuenta, con el saldo a la vista. El identificador de la solicitud nace al montarse el diálogo y
 * no cambia mientras siga abierto: si la respuesta se pierde, reintentar devuelve el mismo pago en vez de cobrar dos
 * veces (add-patient-billing D3). Por eso quien lo usa lo monta en cada apertura.
 */
export function RegisterPaymentDialog({
  patientId,
  balance,
  onRegistered,
  onClose,
}: {
  patientId: number;
  balance: number;
  onRegistered: (payment: PaymentResponse) => void;
  onClose: () => void;
}) {
  const [requestId] = useState(randomUuid);
  const registerMutation = useRegisterPayment(patientId);
  const { register, control, handleSubmit, setError, formState: { errors } } = useForm<RegisterPaymentValues>({
    resolver: zodResolver(registerPaymentSchema),
    mode: "onTouched",
    defaultValues: { amount: "", method: "", reference: "" },
  });

  const amount = parseAmount(useWatch({ control, name: "amount" }));
  const after = amount === null ? null : balanceAfterPayment(balance, amount);

  const submit = (values: RegisterPaymentValues) => {
    registerMutation.mutate(
      {
        amount: Number(values.amount),
        method: values.method as RegisterPaymentRequestMethod,
        reference: values.reference || undefined,
        requestId,
      },
      { onSuccess: onRegistered, onError: (error) => applyServerFieldErrors(error, setError) },
    );
  };

  const { error, isError, isPending } = registerMutation;
  // Con la solicitud ya usada, reenviar daría siempre el mismo rechazo: solo queda mirar la cuenta y empezar otra.
  const reused = getApiProblem(error)?.type === REQUEST_REUSED;
  const hasGeneralError = isError && getFieldErrors(error).length === 0;

  return (
    <Dialog open onOpenChange={(open) => (open || isPending ? null : onClose())}>
      <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-md">
        <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
          <DialogHeader>
            <DialogTitle>Registrar pago</DialogTitle>
            <DialogDescription>Pago a cuenta con fecha de hoy. No se edita: si te equivocas, se anula.</DialogDescription>
          </DialogHeader>
          <div className="rounded-xl border bg-muted/40 px-4 py-3">
            <AccountBalance balance={balance} />
          </div>
          <FormField
            label="Monto (S/)"
            name="amount"
            inputMode="decimal"
            placeholder="0.00"
            register={register}
            error={errors.amount}
            required
          />
          {after !== null && after < 0 ? (
            <p role="status" className="rounded-xl border bg-accent px-4 py-3 text-sm text-accent-foreground">
              Es más de lo que debe: quedarán {formatPen(-after)} a favor del paciente.
            </p>
          ) : null}
          <SelectField
            label="Medio de pago"
            name="method"
            register={register}
            error={errors.method}
            options={methodOptions}
            placeholder="Elige el medio"
            required
          />
          <FormField
            label="Referencia"
            name="reference"
            maxLength={60}
            hint="Opcional: número de operación."
            register={register}
            error={errors.reference}
          />
          {hasGeneralError ? (
            <p role="alert" className="text-sm text-destructive">
              {reused ? REUSED_MESSAGE : getUserFriendlyError(error)}
            </p>
          ) : null}
          <DialogFooter className="gap-2 sm:gap-2">
            <Button type="button" variant="ghost" onClick={onClose} disabled={isPending}>
              {reused ? "Cerrar" : "Cancelar"}
            </Button>
            <Button type="submit" disabled={isPending || reused}>
              {isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
              Registrar pago
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
