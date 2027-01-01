import { useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import type { SubscriptionPlanResponse } from "@/modules/core/services/generated/model";
import { Button } from "@/modules/core/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/modules/core/ui/dialog";
import { FormField } from "@/modules/core/ui/form-field";
import { getUserFriendlyError } from "@/modules/core/utils/apiError";
import { formatPen } from "@/modules/core/utils/money";
import { useSetListPrice } from "../hooks/usePlatformApi";
import { listPriceSchema, type ListPriceValues } from "../schemas/platform";

/**
 * Cambiar el precio de lista mensual de un plan, con confirmación. No cambia los pagos ya registrados: es el precio que
 * ve la clínica en su pantalla de suscripción y el que precarga el registro de un pago.
 */
export function PlanPriceDialog({
  plan,
  onOpenChange,
}: {
  plan: SubscriptionPlanResponse | null;
  onOpenChange: (open: boolean) => void;
}) {
  const setPrice = useSetListPrice();
  const [confirming, setConfirming] = useState<ListPriceValues | null>(null);
  const { register, handleSubmit, reset, formState: { errors } } = useForm<ListPriceValues>({
    resolver: zodResolver(listPriceSchema),
    mode: "onTouched",
    values: { listPrice: plan?.listPrice != null ? plan.listPrice.toFixed(2) : "" },
  });

  const close = (next: boolean) => {
    if (!next) {
      reset();
      setPrice.reset();
      setConfirming(null);
    }
    onOpenChange(next);
  };

  const confirm = () => {
    if (!plan || !confirming) return;
    setPrice.mutate(
      { planCode: plan.code, request: { listPrice: Number(confirming.listPrice) } },
      { onSuccess: () => close(false) },
    );
  };

  return (
    <Dialog open={plan !== null} onOpenChange={close}>
      <DialogContent className="sm:max-w-md">
        {plan && confirming ? (
          <div className="flex flex-col gap-4">
            <DialogHeader>
              <DialogTitle>¿Cambiar el precio del plan {plan.name}?</DialogTitle>
              <DialogDescription>
                {plan.listPrice != null ? `De ${formatPen(plan.listPrice)} a ` : "Pasa a "}
                {formatPen(Number(confirming.listPrice))} al mes. Los pagos ya registrados no cambian.
              </DialogDescription>
            </DialogHeader>
            {setPrice.isError ? (
              <p role="alert" className="text-sm text-destructive">
                {getUserFriendlyError(setPrice.error)}
              </p>
            ) : null}
            <DialogFooter className="gap-2 sm:gap-2">
              <Button variant="ghost" onClick={() => setConfirming(null)} disabled={setPrice.isPending}>
                Volver y corregir
              </Button>
              <Button onClick={confirm} disabled={setPrice.isPending}>
                {setPrice.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
                Cambiar precio
              </Button>
            </DialogFooter>
          </div>
        ) : plan ? (
          <form onSubmit={handleSubmit(setConfirming)} noValidate className="flex flex-col gap-4">
            <DialogHeader>
              <DialogTitle>Precio del plan {plan.name}</DialogTitle>
              <DialogDescription>Precio de lista mensual, en soles.</DialogDescription>
            </DialogHeader>
            <FormField
              label="Precio mensual (S/)"
              name="listPrice"
              inputMode="decimal"
              register={register}
              error={errors.listPrice}
              required
            />
            <DialogFooter className="gap-2 sm:gap-2">
              <Button type="button" variant="ghost" onClick={() => close(false)}>
                Cancelar
              </Button>
              <Button type="submit">Revisar precio</Button>
            </DialogFooter>
          </form>
        ) : null}
      </DialogContent>
    </Dialog>
  );
}
