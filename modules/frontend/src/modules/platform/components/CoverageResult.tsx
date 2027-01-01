import { CheckCircle2 } from "lucide-react";
import type { PlatformSubscriptionPeriodResponse } from "@/modules/core/services/generated/model";
import { Button } from "@/modules/core/ui/button";
import { DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/modules/core/ui/dialog";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";

/**
 * Lo que cubrió un pago o una cortesía recién registrados, con las fechas que devolvió el servidor: no hay vista
 * previa antes de confirmar (add-platform-console design.md D8).
 */
export function CoverageResult({
  title,
  clinicName,
  period,
  onDone,
}: {
  title: string;
  clinicName: string;
  period: PlatformSubscriptionPeriodResponse;
  onDone: () => void;
}) {
  return (
    <div className="flex flex-col gap-5">
      <DialogHeader>
        <DialogTitle className="flex items-center gap-2">
          <CheckCircle2 aria-hidden className="size-5 text-success" />
          {title}
        </DialogTitle>
        <DialogDescription>{clinicName} queda habilitada desde su siguiente operación.</DialogDescription>
      </DialogHeader>
      <p className="flex flex-wrap items-baseline gap-x-2 gap-y-1" role="status">
        <span className="text-sm text-muted-foreground">Cubre del</span>
        <span className="text-2xl font-bold tabular-nums tracking-tight">{calendarDateLabel(period.coversFrom)}</span>
        <span className="text-sm text-muted-foreground">al</span>
        <span className="text-2xl font-bold tabular-nums tracking-tight">{calendarDateLabel(period.coversUntil)}</span>
      </p>
      <DialogFooter>
        <Button onClick={onDone}>Listo</Button>
      </DialogFooter>
    </div>
  );
}
