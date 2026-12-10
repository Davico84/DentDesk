import type { SignerResponse } from "@/modules/core/services/generated/model";

/**
 * Espacios de firma del presupuesto impreso (spec "Firmas del presupuesto impreso"). El papel se firma a mano: el del
 * paciente (o su tutor, si es menor) y el del profesional. Si el presupuesto fue aceptado, bajo la línea del
 * profesional va el firmante registrado; si solo fue presentado, nombre y COP quedan en blanco para completar.
 * Colores fijos neutros a propósito: el papel no se tematiza (design.md D5).
 */
export function BudgetSignatures({ minor, signer }: { minor: boolean; signer?: SignerResponse }) {
  return (
    <section aria-label="Firmas" className="mt-16 grid grid-cols-2 gap-12 break-inside-avoid">
      <div className="flex flex-col gap-1 border-t border-black pt-2 text-sm">
        <span className="font-semibold">{minor ? "Paciente o tutor" : "Paciente"}</span>
      </div>
      <div className="flex flex-col gap-1 border-t border-black pt-2 text-sm">
        <span className="font-semibold">Profesional</span>
        {signer?.fullName ? (
          <>
            <span>{signer.fullName}</span>
            {signer.copNumber ? <span>COP {signer.copNumber}</span> : null}
          </>
        ) : (
          <>
            <span className="mt-3">Nombre: ______________________________</span>
            <span className="mt-2">COP: ______________</span>
          </>
        )}
      </div>
    </section>
  );
}
