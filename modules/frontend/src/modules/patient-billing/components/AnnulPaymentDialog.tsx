import { useForm } from "react-hook-form";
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
import { TextareaField } from "@/modules/core/ui/form-field";
import type { PaymentResponse } from "@/modules/core/services/generated/model";
import { applyServerFieldErrors, getFieldErrors, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { useAnnulPayment } from "../hooks/usePatientBillingApi";
import { annulPaymentSchema, type AnnulPaymentValues } from "../schemas/payment";
import { methodDetail } from "../utils/billingDisplay";

/** Anular un pago con motivo obligatorio: no se borra, queda visible como anulado y deja de contar en el saldo. */
export function AnnulPaymentDialog({
  patientId,
  payment,
  onClose,
}: {
  patientId: number;
  payment: PaymentResponse;
  onClose: () => void;
}) {
  const annul = useAnnulPayment(patientId);
  const { register, handleSubmit, setError, formState: { errors } } = useForm<AnnulPaymentValues>({
    resolver: zodResolver(annulPaymentSchema),
    mode: "onTouched",
    defaultValues: { reason: "" },
  });

  const submit = ({ reason }: AnnulPaymentValues) =>
    annul.mutate(
      { id: payment.id, reason },
      { onSuccess: onClose, onError: (error) => applyServerFieldErrors(error, setError) },
    );

  const serverError = annul.isError && getFieldErrors(annul.error).length === 0 ? getUserFriendlyError(annul.error) : "";

  return (
    <Dialog open onOpenChange={(open) => (open || annul.isPending ? null : onClose())}>
      <DialogContent className="sm:max-w-md">
        <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
          <DialogHeader>
            <DialogTitle>Anular pago</DialogTitle>
            <DialogDescription className="wrap-anywhere">
              {formatPen(payment.amount)} · {methodDetail(payment)}. Seguirá visible como anulado y dejará de descontarse
              del saldo.
            </DialogDescription>
          </DialogHeader>
          <TextareaField label="Motivo" name="reason" register={register} error={errors.reason} required rows={3} />
          {serverError ? (
            <p role="alert" className="text-sm text-destructive">
              {serverError}
            </p>
          ) : null}
          <DialogFooter className="gap-2 sm:gap-2">
            <Button type="button" variant="ghost" onClick={onClose} disabled={annul.isPending}>
              Cancelar
            </Button>
            <Button type="submit" variant="destructive" disabled={annul.isPending}>
              {annul.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
              Anular pago
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
