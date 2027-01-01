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
import { FormField } from "@/modules/core/ui/form-field";
import { applyServerFieldErrors, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { useCreateClinic } from "../hooks/usePlatformApi";
import { createClinicSchema, type CreateClinicValues } from "../schemas/platform";
import { ClinicCreatedSummary } from "./ClinicCreatedSummary";

/**
 * Alta de una clínica con su primer administrador: crea la clínica en prueba y le envía la invitación. Al terminar
 * muestra a quién se invitó y hasta cuándo vale la invitación; la clínica ya aparece en la lista.
 */
export function CreateClinicDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const create = useCreateClinic();
  const { register, handleSubmit, reset, setError, formState: { errors } } = useForm<CreateClinicValues>({
    resolver: zodResolver(createClinicSchema),
    mode: "onTouched",
    defaultValues: { organizationName: "", adminEmail: "" },
  });

  const close = (next: boolean) => {
    if (!next) {
      reset();
      create.reset();
    }
    onOpenChange(next);
  };

  const submit = (values: CreateClinicValues) =>
    create.mutate(values, {
      onError: (error) => {
        if (!applyServerFieldErrors(error, setError)) {
          setError("root", { type: "server", message: getUserFriendlyError(error) });
        }
      },
    });

  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent className="sm:max-w-md">
        {create.data ? (
          <ClinicCreatedSummary clinic={create.data} onDone={() => close(false)} />
        ) : (
          <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
            <DialogHeader>
              <DialogTitle>Nueva clínica</DialogTitle>
              <DialogDescription>
                Empieza con 30 días de prueba. Su administrador recibe un correo para crear su cuenta.
              </DialogDescription>
            </DialogHeader>
            <FormField
              label="Nombre de la clínica"
              name="organizationName"
              register={register}
              error={errors.organizationName}
              maxLength={120}
              required
            />
            <FormField
              label="Correo del administrador"
              name="adminEmail"
              type="email"
              inputMode="email"
              register={register}
              error={errors.adminEmail}
              maxLength={254}
              required
            />
            {errors.root ? (
              <p role="alert" className="text-sm text-destructive">
                {errors.root.message}
              </p>
            ) : null}
            <DialogFooter className="gap-2 sm:gap-2">
              <Button type="button" variant="ghost" onClick={() => close(false)} disabled={create.isPending}>
                Cancelar
              </Button>
              <Button type="submit" disabled={create.isPending}>
                {create.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
                Dar de alta
              </Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
