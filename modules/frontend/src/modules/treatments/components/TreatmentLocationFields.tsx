import type { FieldErrors, FieldValues, Path, UseFormRegister } from "react-hook-form";
import { FormField, SelectField } from "@/modules/core/ui/form-field";
import { applicableSurfaces, isFdiValid } from "@/modules/core/utils/fdiTeeth";
import { LOCATION_KINDS, parseTeeth, type LocationFormValues, type LocationKind } from "../schemas/treatment";
import { LOCATION_KIND_LABEL, SURFACE_NAME } from "../utils/treatmentDisplay";

const KIND_OPTIONS = LOCATION_KINDS.map((kind) => ({ value: kind, label: LOCATION_KIND_LABEL[kind] }));

/**
 * Dónde se aplicó el tratamiento: general, una pieza (con las superficies que le aplican) o un rango de piezas. Solo
 * ofrece las superficies de la pieza escrita: una superficie que no aplica no se puede elegir. Las reglas viven en el
 * schema; aquí solo se pintan los campos.
 */
export function TreatmentLocationFields<T extends FieldValues & LocationFormValues>({
  register,
  errors,
  kind,
  teeth,
}: {
  register: UseFormRegister<T>;
  errors: FieldErrors<LocationFormValues>;
  kind: LocationKind;
  teeth: string;
}) {
  const field = (name: keyof LocationFormValues) => name as Path<T>;
  const [tooth] = parseTeeth(teeth);
  const surfaces = kind === "TOOTH" && tooth !== undefined && isFdiValid(tooth) ? applicableSurfaces(tooth) : [];

  return (
    <div className="flex flex-col gap-4">
      <SelectField
        label="Ubicación"
        name={field("kind")}
        register={register}
        error={errors.kind}
        options={KIND_OPTIONS}
        placeholder="Elige la ubicación"
        required
      />
      {kind === "TOOTH" ? (
        <FormField
          label="Pieza (FDI)"
          name={field("teeth")}
          inputMode="numeric"
          placeholder="16"
          register={register}
          error={errors.teeth}
          required
        />
      ) : null}
      {kind === "TOOTH_RANGE" ? (
        <FormField
          label="Piezas del rango (FDI)"
          name={field("teeth")}
          placeholder="14, 15, 16"
          hint="En orden, separadas por coma."
          register={register}
          error={errors.teeth}
          required
        />
      ) : null}
      {surfaces.length > 0 ? (
        <fieldset className="flex flex-col gap-2">
          <legend className="text-sm font-medium">Superficies (opcional)</legend>
          <div className="flex flex-wrap gap-3">
            {surfaces.map((surface) => (
              <label key={surface} className="flex items-center gap-2 text-sm">
                <input type="checkbox" value={surface} className="size-4 accent-primary" {...register(field("surfaces"))} />
                {SURFACE_NAME[surface]}
              </label>
            ))}
          </div>
          {errors.surfaces?.message ? (
            <p role="alert" className="text-sm text-destructive">
              {errors.surfaces.message}
            </p>
          ) : null}
        </fieldset>
      ) : null}
    </div>
  );
}
