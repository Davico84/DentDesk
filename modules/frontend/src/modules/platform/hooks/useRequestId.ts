import { useCallback, useRef } from "react";
import { randomUuid } from "@/modules/core/utils/randomUuid";

/**
 * Identificador de solicitud de un pago o una cortesía (add-platform-console design.md D7). El mismo registro
 * reintentado con los mismos datos lleva el mismo id, y la API no lo duplica. Cambiar un dato da un id nuevo (la API
 * rechazaría el mismo id con otros datos), y tras un registro exitoso o un `409 subscription-request-reused` el
 * siguiente intento también empieza con uno nuevo (`reset`).
 */
export function useRequestId() {
  const current = useRef<{ id: string; key: string } | null>(null);

  const idFor = useCallback((values: unknown) => {
    const key = JSON.stringify(values);
    if (current.current?.key !== key) current.current = { id: randomUuid(), key };
    return current.current.id;
  }, []);

  const reset = useCallback(() => {
    current.current = null;
  }, []);

  return { idFor, reset };
}
