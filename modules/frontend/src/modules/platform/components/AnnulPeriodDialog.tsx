import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import type { PlatformSubscriptionPeriodResponse } from "@/modules/core/services/generated/model";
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
import { applyServerFieldErrors, getApiProblem, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { useAnnulPeriod } from "../hooks/usePlatformApi";
import { annulSchema, type AnnulValues } from "../schemas/platform";
import { periodKindLabel } from "../utils/platformDisplay";
import { PERIOD_NOT_LAST } from "../utils/platformErrors";
import type { ClinicRef } from "./PaymentDialog";

/**
 * Anular el último periodo vigente, con motivo obligatorio. Avisa que deja de cubrir al instante. Si apareció otro
 * periodo posterior mientras tanto, la API responde `409` y la pantalla lo explica (el detalle se refresca solo).
 */
export function AnnulPeriodDialog({
  clinic,
  period,
  onOpenChange,
}: {
  clinic: ClinicRef;
  period: PlatformSubscriptionPeriodResponse | null;
  onOpenChange: (open: boolean) => void;
}) {
  const annul = useAnnulPeriod(clinic.organizationId);
  const { register, handleSubmit, reset, setError, formState: { errors } } = useForm<AnnulValues>({
    resolver: zodResolver(annulSchema),
    mode: "onTouched",
    defaultValues: { reason: "" },
  });

  const close = (next: boolean) => {
    if (!next) {
      reset();
      annul.reset();
    }
    onOpenChange(next);
  };

  const submit = (values: AnnulValues) => {
    if (!period) return;
    annul.mutate(
      { periodId: period.id, request: values },
      {
        onSuccess: () => close(false),
        onError: (error) => {
          if (getApiProblem(error)?.type === PERIOD_NOT_LAST) {
            setError("root", {
              type: "server",
              message: "Hay un periodo más reciente sin anular: anula primero ese. El historial ya está actualizado.",
            });
          } else if (!applyServerFieldErrors(error, setError)) {
            setError("root", { type: "server", message: getUserFriendlyError(error) });
          }
        },
      },
    );
  };

  return (
    <Dialog open={period !== null} onOpenChange={close}>
      <DialogContent className="sm:max-w-md">
        {period ? (
          <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
            <DialogHeader>
              <DialogTitle>¿Anular este {periodKindLabel(period).toLowerCase()}?</DialogTitle>
              <DialogDescription>
                {clinic.name}: del {calendarDateLabel(period.coversFrom)} al {calendarDateLabel(period.coversUntil)}. Deja
                de cubrir al instante. Si la clínica debía seguir habilitada, registra el correcto enseguida.
              </DialogDescription>
            </DialogHeader>
            <TextareaField label="Motivo" name="reason" register={register} error={errors.reason} required />
            {errors.root ? (
              <p role="alert" className="text-sm text-destructive">
                {errors.root.message}
              </p>
            ) : null}
            <DialogFooter className="gap-2 sm:gap-2">
              <Button type="button" variant="ghost" onClick={() => close(false)} disabled={annul.isPending}>
                Cancelar
              </Button>
              <Button type="submit" variant="destructive" disabled={annul.isPending}>
                {annul.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
                Anular
              </Button>
            </DialogFooter>
          </form>
        ) : null}
      </DialogContent>
    </Dialog>
  );
}
