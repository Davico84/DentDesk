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
import type { ProcedureResponse } from "@/modules/core/services/generated/model";
import { applyServerFieldErrors, getApiProblem, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { useCreateProcedure, useUpdateProcedure } from "../hooks/useTreatmentsApi";
import { procedureSchema, type ProcedureValues } from "../schemas/procedure";

const NAME_TAKEN = "/errors/procedure-name-taken";
const CODE_TAKEN = "/errors/procedure-code-taken";

/**
 * Agregar o editar un procedimiento del tarifario (solo ADMIN). Un nombre o código repetido en la clínica (`409`) se
 * muestra en su campo; el nuevo precio rige para los tratamientos que se registren desde ahora.
 */
export function ProcedureFormDialog({
  procedure,
  open,
  onOpenChange,
}: {
  procedure: ProcedureResponse | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const create = useCreateProcedure();
  const update = useUpdateProcedure();
  const pending = create.isPending || update.isPending;
  const { register, handleSubmit, reset, setError, formState: { errors } } = useForm<ProcedureValues>({
    resolver: zodResolver(procedureSchema),
    mode: "onTouched",
    values: {
      name: procedure?.name ?? "",
      code: procedure?.code ?? "",
      price: procedure ? procedure.price.toFixed(2) : "",
    },
  });

  const close = (next: boolean) => {
    if (!next) reset();
    onOpenChange(next);
  };

  const onError = (error: unknown) => {
    const type = getApiProblem(error)?.type;
    if (type === NAME_TAKEN) setError("name", { type: "server", message: getUserFriendlyError(error) });
    else if (type === CODE_TAKEN) setError("code", { type: "server", message: getUserFriendlyError(error) });
    else applyServerFieldErrors(error, setError);
  };

  const submit = (values: ProcedureValues) => {
    const data = { name: values.name, code: values.code || undefined, price: Number(values.price) };
    const options = { onSuccess: () => close(false), onError };
    if (procedure) update.mutate({ id: procedure.id, data }, options);
    else create.mutate(data, options);
  };

  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent className="sm:max-w-md">
        <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
          <DialogHeader>
            <DialogTitle>{procedure ? "Editar procedimiento" : "Agregar procedimiento"}</DialogTitle>
            <DialogDescription>
              {procedure
                ? "El nuevo precio rige para los tratamientos que se registren desde ahora."
                : "Quedará disponible para registrar tratamientos."}
            </DialogDescription>
          </DialogHeader>
          <FormField label="Nombre" name="name" register={register} error={errors.name} required />
          <FormField label="Código" name="code" register={register} error={errors.code} hint="Opcional." />
          <FormField
            label="Precio (S/)"
            name="price"
            inputMode="decimal"
            placeholder="80.00"
            register={register}
            error={errors.price}
            required
          />
          <DialogFooter className="gap-2 sm:gap-2">
            <Button type="button" variant="ghost" onClick={() => close(false)} disabled={pending}>
              Cancelar
            </Button>
            <Button type="submit" disabled={pending}>
              {pending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
              Guardar
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
