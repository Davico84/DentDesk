import { useState } from "react";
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
import { FormField, TextareaField } from "@/modules/core/ui/form-field";
import { applyServerFieldErrors, getApiProblem, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { useGrantCourtesy } from "../hooks/usePlatformApi";
import { useRequestId } from "../hooks/useRequestId";
import { courtesySchema, type CourtesyValues } from "../schemas/platform";
import { REQUEST_REUSED } from "../utils/platformErrors";
import { CoverageResult } from "./CoverageResult";
import type { ClinicRef } from "./PaymentDialog";

/**
 * Dar días de cortesía a una clínica, con motivo obligatorio y confirmación. Al guardar muestra qué fechas cubren. Como
 * el pago, un reintento con los mismos datos no duplica los días (design.md D7).
 */
export function CourtesyDialog({
  clinic,
  open,
  onOpenChange,
}: {
  clinic: ClinicRef;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const courtesy = useGrantCourtesy(clinic.organizationId);
  const requestId = useRequestId();
  const [confirming, setConfirming] = useState<CourtesyValues | null>(null);
  const [failure, setFailure] = useState<string | null>(null);
  const { register, handleSubmit, reset, setError, formState: { errors } } = useForm<CourtesyValues>({
    resolver: zodResolver(courtesySchema),
    mode: "onTouched",
    defaultValues: { days: 15, reason: "" },
  });

  const close = (next: boolean) => {
    if (!next) {
      reset();
      courtesy.reset();
      requestId.reset();
      setConfirming(null);
      setFailure(null);
    }
    onOpenChange(next);
  };

  const confirm = () => {
    if (!confirming) return;
    setFailure(null);
    courtesy.mutate(
      { ...confirming, requestId: requestId.idFor(confirming) },
      {
        onSuccess: () => requestId.reset(),
        onError: (error) => {
          if (getApiProblem(error)?.type === REQUEST_REUSED) {
            requestId.reset();
            setFailure("Ese registro ya se usó con otros datos. Revisa la cortesía y vuelve a confirmar.");
          } else if (applyServerFieldErrors(error, setError)) {
            setConfirming(null);
          } else {
            setFailure(`${getUserFriendlyError(error)} Si reintentas con los mismos datos, no se duplica.`);
          }
        },
      },
    );
  };

  const days = confirming?.days === 1 ? "1 día" : `${confirming?.days} días`;

  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent className="sm:max-w-md">
        {courtesy.data ? (
          <CoverageResult
            title="Cortesía registrada"
            clinicName={clinic.name}
            period={courtesy.data}
            onDone={() => close(false)}
          />
        ) : confirming ? (
          <div className="flex flex-col gap-4">
            <DialogHeader>
              <DialogTitle>¿Dar {days} de cortesía?</DialogTitle>
              <DialogDescription>
                A {clinic.name} ({clinic.slug}), sin costo. Motivo: “{confirming.reason}”.
              </DialogDescription>
            </DialogHeader>
            {failure ? (
              <p role="alert" className="text-sm text-destructive">
                {failure}
              </p>
            ) : null}
            <DialogFooter className="gap-2 sm:gap-2">
              <Button variant="ghost" onClick={() => setConfirming(null)} disabled={courtesy.isPending}>
                Volver y corregir
              </Button>
              <Button onClick={confirm} disabled={courtesy.isPending}>
                {courtesy.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
                {failure ? "Reintentar" : "Dar cortesía"}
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
              <DialogTitle>Dar cortesía</DialogTitle>
              <DialogDescription>Días sin costo para {clinic.name}, a continuación de lo ya cubierto.</DialogDescription>
            </DialogHeader>
            <FormField
              label="Días"
              name="days"
              type="number"
              inputMode="numeric"
              register={register}
              error={errors.days}
              valueAsNumber
              required
            />
            <TextareaField label="Motivo" name="reason" register={register} error={errors.reason} required />
            <DialogFooter className="gap-2 sm:gap-2">
              <Button type="button" variant="ghost" onClick={() => close(false)}>
                Cancelar
              </Button>
              <Button type="submit">Revisar cortesía</Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
