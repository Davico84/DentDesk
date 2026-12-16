import type { PaymentAnnulmentResponse } from "@/modules/core/services/generated/model";
import { CLINIC_TIMEZONE } from "@/modules/core/utils/clinicDate";
import { instantToClinicLocal } from "@/modules/core/utils/clinicTime";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";

/** Por qué, quién y cuándo se anuló un pago. */
export function PaymentAnnulmentNote({ annulment }: { annulment: PaymentAnnulmentResponse }) {
  const { date, time } = instantToClinicLocal(annulment.annulledAt, CLINIC_TIMEZONE);
  return (
    <p className="mt-1 wrap-anywhere text-sm text-destructive">
      Anulado: {annulment.reason}
      <span className="block text-xs text-muted-foreground">
        {annulment.annulledByName} · {calendarDateLabel(date)}, {time}
      </span>
    </p>
  );
}
