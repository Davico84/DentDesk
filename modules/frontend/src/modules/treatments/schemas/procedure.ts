import { z } from "zod";

/** Importe en soles: no negativo y con hasta dos decimales (paridad con `@DecimalMin("0.00") @Digits(8, 2)`). */
export const AMOUNT = /^\d{1,8}(\.\d{1,2})?$/;

/**
 * Paridad con `ProcedureRequest` del backend (`docs/coding-style.md` §7): nombre `@NotBlank @Size(max = 150)`, código
 * `@Size(max = 30)` y opcional (vacío = sin código), precio `@NotNull`, no negativo, hasta dos decimales. Que el
 * nombre o el código ya existan en la clínica lo decide el servidor: su `409` se muestra en el campo.
 */
export const procedureSchema = z.object({
  name: z.string().trim().min(1, "El nombre es obligatorio").max(150, "El nombre admite hasta 150 caracteres"),
  code: z.string().trim().max(30, "El código admite hasta 30 caracteres"),
  price: z
    .string()
    .trim()
    .min(1, "El precio es obligatorio")
    .regex(AMOUNT, "El precio debe ser un importe no negativo con hasta dos decimales"),
});

export type ProcedureValues = z.infer<typeof procedureSchema>;
