import { useEffect } from "react";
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
import type { TreatmentPlanItemRequest, TreatmentPlanItemResponse } from "@/modules/core/services/generated/model";
import { applyServerFieldErrors, getFieldErrors, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { TreatmentLocationFields } from "@/modules/treatments/components/TreatmentLocationFields";
import { useProcedures } from "@/modules/treatments/hooks/useTreatmentsApi";
import { parseTeeth } from "@/modules/treatments/schemas/treatment";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { useAddPlanItem, useUpdatePlanItem } from "../hooks/useTreatmentPlansApi";
import { planItemSchema, type PlanItemValues } from "../schemas/planItem";

const SERVER_FIELD: Record<string, keyof PlanItemValues> = {
  "location.teeth": "teeth",
  "location.surfaces": "surfaces",
  location: "teeth",
  "location.kind": "kind",
};

/**
 * Agregar o editar un ítem del presupuesto en borrador: procedimiento del tarifario activo (precarga su precio),
 * ubicación con las mismas reglas que un tratamiento e importe ajustable.
 */
export function PlanItemDialog({
  patientId,
  planId,
  item,
  open,
  onOpenChange,
}: {
  patientId: number;
  planId: number;
  item: TreatmentPlanItemResponse | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const procedures = useProcedures("", true);
  const add = useAddPlanItem(patientId, planId);
  const update = useUpdatePlanItem(patientId, planId);
  const mutation = item ? update : add;
  const { register, handleSubmit, reset, setError, setValue, control, formState: { errors, dirtyFields } } =
    useForm<PlanItemValues>({
      resolver: zodResolver(planItemSchema),
      mode: "onTouched",
      values: {
        procedureId: item ? String(item.procedureId) : "",
        kind: item?.locationKind ?? "GENERAL",
        teeth: item ? item.teeth.join(", ") : "",
        surfaces: item?.surfaces ?? [],
        price: item ? item.price.toFixed(2) : "",
      },
    });

  const procedureId = useWatch({ control, name: "procedureId" });
  const kind = useWatch({ control, name: "kind" });
  const teeth = useWatch({ control, name: "teeth" });
  const selected = procedures.data?.find((p) => String(p.id) === procedureId);

  // Elegir otro procedimiento precarga su precio; al editar, el precio del ítem se respeta hasta que se cambie.
  useEffect(() => {
    if (selected && dirtyFields.procedureId) setValue("price", selected.price.toFixed(2));
  }, [selected, dirtyFields.procedureId, setValue]);

  const close = (next: boolean) => {
    if (!next) {
      reset();
      mutation.reset();
    }
    onOpenChange(next);
  };

  const submit = (values: PlanItemValues) => {
    const data: TreatmentPlanItemRequest = {
      procedureId: Number(values.procedureId),
      location: {
        kind: values.kind,
        teeth: values.kind === "GENERAL" ? [] : parseTeeth(values.teeth),
        surfaces: values.kind === "TOOTH" ? (values.surfaces as TreatmentPlanItemRequest["location"]["surfaces"]) : [],
      },
      price: values.price === "" ? undefined : Number(values.price),
    };
    const options = {
      onSuccess: () => close(false),
      onError: (error: unknown) => {
        for (const fieldError of getFieldErrors(error)) {
          const field = SERVER_FIELD[fieldError.field ?? ""];
          if (field) setError(field, { type: "server", message: fieldError.message });
        }
        applyServerFieldErrors(error, setError);
      },
    };
    if (item) update.mutate({ itemId: item.id, data }, options);
    else add.mutate(data, options);
  };

  const serverError =
    mutation.isError && getFieldErrors(mutation.error).length === 0 ? getUserFriendlyError(mutation.error) : "";
  const options = (procedures.data ?? []).map((p) => ({
    value: String(p.id),
    label: `${p.name}${p.code ? ` (${p.code})` : ""} · ${formatPen(p.price)}`,
  }));

  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-lg">
        <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
          <DialogHeader>
            <DialogTitle>{item ? "Editar ítem" : "Agregar ítem al presupuesto"}</DialogTitle>
            <DialogDescription>Un ítem es un acto: tres obturaciones son tres ítems.</DialogDescription>
          </DialogHeader>
          <SelectField
            label="Procedimiento"
            name="procedureId"
            register={register}
            error={errors.procedureId}
            options={options}
            placeholder="Elige un procedimiento"
            required
          />
          <TreatmentLocationFields register={register} errors={errors} kind={kind} teeth={teeth} />
          <FormField
            label="Precio (S/)"
            name="price"
            inputMode="decimal"
            placeholder={selected ? selected.price.toFixed(2) : "0.00"}
            hint="Precargado del tarifario; puedes ajustarlo."
            register={register}
            error={errors.price}
          />
          {serverError ? (
            <p role="alert" className="text-sm text-destructive">
              {serverError}
            </p>
          ) : null}
          <DialogFooter className="gap-2 sm:gap-2">
            <Button type="button" variant="ghost" onClick={() => close(false)} disabled={mutation.isPending}>
              Cancelar
            </Button>
            <Button type="submit" disabled={mutation.isPending}>
              {mutation.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
              Guardar
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
