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
import { planReasonSchema, type PlanReasonValues } from "../schemas/planItem";

/**
 * Cerrar el plan con un motivo: anular (motivo opcional) o abandonar (obligatorio). Es una acción de consecuencia: el
 * plan queda en el historial y no vuelve a abrirse.
 */
export function PlanReasonDialog({
  open,
  onOpenChange,
  title,
  description,
  confirmLabel,
  required,
  pending,
  error,
  onConfirm,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  description: string;
  confirmLabel: string;
  required: boolean;
  pending: boolean;
  error: string;
  onConfirm: (reason: string) => void;
}) {
  const { register, handleSubmit, reset, formState: { errors } } = useForm<PlanReasonValues>({
    resolver: zodResolver(planReasonSchema(required)),
    mode: "onTouched",
    defaultValues: { reason: "" },
  });

  const close = (next: boolean) => {
    if (!next) reset();
    onOpenChange(next);
  };

  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent className="sm:max-w-md">
        <form onSubmit={handleSubmit((values) => onConfirm(values.reason.trim()))} noValidate className="flex flex-col gap-4">
          <DialogHeader>
            <DialogTitle>{title}</DialogTitle>
            <DialogDescription>{description}</DialogDescription>
          </DialogHeader>
          <TextareaField
            label={required ? "Motivo" : "Motivo (opcional)"}
            name="reason"
            register={register}
            error={errors.reason}
            required={required}
            rows={3}
          />
          {error ? (
            <p role="alert" className="text-sm text-destructive">
              {error}
            </p>
          ) : null}
          <DialogFooter className="gap-2 sm:gap-2">
            <Button type="button" variant="ghost" onClick={() => close(false)} disabled={pending}>
              Cancelar
            </Button>
            <Button type="submit" disabled={pending}>
              {pending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
              {confirmLabel}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
