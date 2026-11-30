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
import { FormField, SelectField, TextareaField } from "@/modules/core/ui/form-field";
import type { RegisterTreatmentRequest } from "@/modules/core/services/generated/model";
import { applyServerFieldErrors, getFieldErrors, getUserFriendlyError } from "@/modules/core/utils/apiError";
import { clinicToday } from "@/modules/core/utils/clinicDate";
import { useProcedures, useRegisterTreatment } from "../hooks/useTreatmentsApi";
import { parseTeeth, registerTreatmentSchema, type RegisterTreatmentValues } from "../schemas/treatment";
import { formatPen } from "../utils/treatmentDisplay";
import { TreatmentLocationFields } from "./TreatmentLocationFields";

const SERVER_FIELD: Record<string, keyof RegisterTreatmentValues> = {
  "location.teeth": "teeth",
  "location.surfaces": "surfaces",
  location: "teeth",
  "location.kind": "kind",
};

/**
 * Registrar un tratamiento realizado: procedimiento del tarifario activo (precarga su precio, ajustable), fecha, dónde
 * se aplicó, importe y observación. Desde una nota se envía enlazado a ella. Lo que decide el servidor (Historia no
 * sellada, procedimiento desactivado, sin capacidad clínica) se muestra en el diálogo.
 */
export function RegisterTreatmentDialog({
  patientId,
  consultationNoteId,
  open,
  onOpenChange,
}: {
  patientId: number;
  consultationNoteId?: number;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const procedures = useProcedures("", true);
  const registerMutation = useRegisterTreatment(patientId);
  const { register, handleSubmit, reset, setError, setValue, control, formState: { errors } } =
    useForm<RegisterTreatmentValues>({
      resolver: zodResolver(registerTreatmentSchema),
      mode: "onTouched",
      defaultValues: {
        procedureId: "",
        performedOn: clinicToday(),
        kind: "GENERAL",
        teeth: "",
        surfaces: [],
        price: "",
        observation: "",
      },
    });

  const procedureId = useWatch({ control, name: "procedureId" });
  const kind = useWatch({ control, name: "kind" });
  const teeth = useWatch({ control, name: "teeth" });
  const selected = procedures.data?.find((p) => String(p.id) === procedureId);

  // Al elegir un procedimiento se precarga su precio; quien registra lo puede ajustar después.
  useEffect(() => {
    if (selected) setValue("price", selected.price.toFixed(2));
  }, [selected, setValue]);

  const close = (next: boolean) => {
    if (!next) {
      reset();
      registerMutation.reset();
    }
    onOpenChange(next);
  };

  const submit = (values: RegisterTreatmentValues) => {
    const data: RegisterTreatmentRequest = {
      procedureId: Number(values.procedureId),
      performedOn: values.performedOn,
      location: {
        kind: values.kind,
        teeth: values.kind === "GENERAL" ? [] : parseTeeth(values.teeth),
        surfaces: values.kind === "TOOTH" ? (values.surfaces as RegisterTreatmentRequest["location"]["surfaces"]) : [],
      },
      price: values.price === "" ? undefined : Number(values.price),
      observation: values.observation.trim() || undefined,
      consultationNoteId,
    };
    registerMutation.mutate(data, {
      onSuccess: () => close(false),
      onError: (error) => {
        for (const fieldError of getFieldErrors(error)) {
          const field = SERVER_FIELD[fieldError.field ?? ""];
          if (field) setError(field, { type: "server", message: fieldError.message });
        }
        applyServerFieldErrors(error, setError);
      },
    });
  };

  const serverError =
    registerMutation.isError && getFieldErrors(registerMutation.error).length === 0
      ? getUserFriendlyError(registerMutation.error)
      : "";
  const options = (procedures.data ?? []).map((p) => ({
    value: String(p.id),
    label: `${p.name}${p.code ? ` (${p.code})` : ""} · ${formatPen(p.price)}`,
  }));

  return (
    <Dialog open={open} onOpenChange={close}>
      <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-lg">
        <form onSubmit={handleSubmit(submit)} noValidate className="flex flex-col gap-4">
          <DialogHeader>
            <DialogTitle>Registrar tratamiento</DialogTitle>
            <DialogDescription>
              Lo que se realizó al paciente. Queda firmado con tu credencial y no se edita: si te equivocas, lo anulas y
              registras otro.
            </DialogDescription>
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
          <FormField
            label="Fecha de realización"
            name="performedOn"
            type="date"
            register={register}
            error={errors.performedOn}
            required
          />
          <TreatmentLocationFields register={register} errors={errors} kind={kind} teeth={teeth} />
          <FormField
            label="Importe (S/)"
            name="price"
            inputMode="decimal"
            placeholder={selected ? selected.price.toFixed(2) : "0.00"}
            hint="Precargado del tarifario; puedes ajustarlo."
            register={register}
            error={errors.price}
          />
          <TextareaField label="Observación" name="observation" register={register} error={errors.observation} rows={2} />
          {serverError ? (
            <p role="alert" className="text-sm text-destructive">
              {serverError}
            </p>
          ) : null}
          <DialogFooter className="gap-2 sm:gap-2">
            <Button type="button" variant="ghost" onClick={() => close(false)} disabled={registerMutation.isPending}>
              Cancelar
            </Button>
            <Button type="submit" disabled={registerMutation.isPending}>
              {registerMutation.isPending ? <Loader2 className="mr-2 size-4 animate-spin" /> : null}
              Registrar
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
