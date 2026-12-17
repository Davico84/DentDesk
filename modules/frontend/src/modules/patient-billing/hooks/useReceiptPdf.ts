import { useQuery } from "@tanstack/react-query";
import type { ReceiptContent } from "../utils/receiptContent";
import { loadReceiptLogo } from "../utils/receiptLogo";
import { renderReceiptPdf } from "../utils/renderReceiptPdf";

/**
 * El PDF de la constancia, preparado al abrir su diálogo (add-patient-billing D7): `navigator.share` exige llamarse justo tras
 * el toque, y generarlo en ese momento podría perder el permiso del gesto. Se descarta al cerrar.
 */
export function useReceiptPdf(content: ReceiptContent, logoUrl: string | null, brandColor: string | null) {
  return useQuery({
    queryKey: ["receipt-pdf", content, logoUrl, brandColor],
    queryFn: async () => renderReceiptPdf(content, await loadReceiptLogo(logoUrl), brandColor),
    networkMode: "always",
    refetchOnWindowFocus: false,
    staleTime: Infinity,
    gcTime: 0,
    retry: false,
  });
}
