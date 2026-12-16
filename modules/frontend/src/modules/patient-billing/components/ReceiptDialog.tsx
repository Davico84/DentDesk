import { Loader2 } from "lucide-react";
import { InfoRow } from "@/modules/core/components/InfoCard";
import type { PatientResponse, PaymentResponse } from "@/modules/core/services/generated/model";
import { Button } from "@/modules/core/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/modules/core/ui/dialog";
import { useBrandingStore } from "@/store/useBrandingStore";
import { useSessionStore } from "@/store/useSessionStore";
import { useReceiptPdf } from "../hooks/useReceiptPdf";
import { receiptContent } from "../utils/receiptContent";
import { receiptPhone, receiptWhatsappUrl } from "../utils/receiptWhatsapp";
import { ReceiptActions } from "./ReceiptActions";

/** Constancia de un pago: lo que dirá el PDF y las formas de entregarlo, habilitadas cuando el archivo está listo. */
export function ReceiptDialog({
  patient,
  payment,
  onClose,
}: {
  patient: PatientResponse;
  payment: PaymentResponse;
  onClose: () => void;
}) {
  const clinicName = useSessionStore.use.user()?.organizationName ?? "";
  const logoUrl = useBrandingStore.use.logoUrl();
  const brandColor = useBrandingStore.use.brandColor();
  const content = receiptContent({ clinicName, patientName: patient.fullName ?? "", payment });
  const pdf = useReceiptPdf(content, logoUrl, brandColor);

  return (
    <Dialog open onOpenChange={(open) => (open ? null : onClose())}>
      <DialogContent className="max-h-[90dvh] overflow-y-auto sm:max-w-md">
        <DialogHeader>
          <DialogTitle>Constancia de pago {content.number}</DialogTitle>
          <DialogDescription>{content.disclaimer}</DialogDescription>
        </DialogHeader>
        {content.annulled ? (
          <p className="rounded-xl border border-destructive/30 bg-destructive/5 px-4 py-2 text-center font-semibold text-destructive">
            ANULADO
          </p>
        ) : null}
        <dl className="flex flex-col gap-2.5 wrap-anywhere rounded-xl border px-4 py-3 text-sm">
          <InfoRow label="Paciente" value={content.patientName} />
          <InfoRow label="Monto" value={content.amount} />
          {[...content.details, content.balance].map((row) => (
            <InfoRow key={row.label} label={row.label} value={row.value} />
          ))}
        </dl>
        {pdf.data ? (
          <ReceiptActions file={pdf.data} whatsappUrl={receiptWhatsappUrl(receiptPhone(patient), clinicName)} />
        ) : pdf.isError && !pdf.isFetching ? (
          <div role="alert" className="flex flex-wrap items-center justify-between gap-2 text-sm text-destructive">
            <span>No pudimos preparar el PDF.</span>
            <Button variant="outline" size="sm" onClick={() => void pdf.refetch()}>
              Reintentar
            </Button>
          </div>
        ) : (
          <p role="status" className="flex items-center gap-2 text-sm text-muted-foreground">
            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
            Preparando el PDF…
          </p>
        )}
      </DialogContent>
    </Dialog>
  );
}
