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
import type { TreatmentResponse } from "@/modules/core/services/generated/model";
import { applyServerFieldErrors, getFieldErrors, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { useAnnulTreatment } from "../hooks/useTreatmentsApi";
import { annulTreatmentSchema, type AnnulTreatmentValues } from "../schemas/treatment";

/**
 * Anular un tratamiento con motivo obligatorio. No se edita ni se borra: queda visible como anulado y la corrección es
 * registrar otro. El error del servidor (ya anulado, sin capacidad) se muestra en el diálogo.
 */
export function AnnulTreatmentDialog({
  patientId,
  treatment,
  onClose,
}: {
  patientId: number;
  treatment: TreatmentResponse | null;
  onClose: () => void;
}) {
  const annul = useAnnulTreatment(patientId);
  const { register, handleSubmit, reset, setError, formState: { errors } } = useForm<AnnulTreatmentValues>({
    resolver: zodResolver(annulTreatmentSchema),
    mode: "onTouched",
    defaultValues: { reason: "" },
  });

  const close = () => {
    reset();
    annul.reset();
    onClose();
  };

  const submit = (values: AnnulTreatmentValues) => {
    if (!treatment) return;
    annul.mutate(
      { id: treatment.id, reason: values.reason },
      {
        onSuccess: close,
        onError: (error) => {
          if (getFieldErrors(error).length > 0) applyServerFieldErrors(error, setError);
        },
      },
    );
  };

  const serverError = annul.isError && getFieldErrors(annul.error).length === 0 ? getUserFriendlyError(annul.error) : "";

  return (
    <Dialog open={treatment !== null} onOpenChange={(open) => (open ? null : close())}>
      <DialogContent className="sm:max-w-md">
        <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
          <DialogHeader>
            <DialogTitle>Anular tratamiento</DialogTitle>
            <DialogDescription>
              {treatment?.procedureName}. Seguirá visible como anulado; para corregirlo, registra uno nuevo.
            </DialogDescription>
          </DialogHeader>
          <TextareaField label="Motivo" name="reason" register={register} error={errors.reason} required rows={3} />
          {serverError ? (
            <p role="alert" className="text-sm text-destructive">
              {serverError}
            </p>
          ) : null}
          <DialogFooter className="gap-2 sm:gap-2">
            <Button type="button" variant="ghost" onClick={close} disabled={annul.isPending}>
              Cancelar
            </Button>
            <Button type="submit" variant="destructive" disabled={annul.isPending}>
              {annul.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
              Anular
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
