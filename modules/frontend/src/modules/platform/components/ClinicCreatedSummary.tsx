import { CheckCircle2 } from "lucide-react";
import type { PlatformOrganizationResponse } from "@/modules/core/services/generated/model";
import { Button } from "@/modules/core/ui/button";
import { DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/modules/core/ui/dialog";
import { dateLabel } from "@/modules/core/utils/dateLabel";

/** Resultado del alta: la clínica creada, a quién se invitó y hasta cuándo vale la invitación. */
export function ClinicCreatedSummary({ clinic, onDone }: { clinic: PlatformOrganizationResponse; onDone: () => void }) {
  return (
    <div className="flex flex-col gap-4">
      <DialogHeader>
        <DialogTitle className="flex items-center gap-2">
          <CheckCircle2 aria-hidden className="size-5 text-success" />
          Clínica dada de alta
        </DialogTitle>
        <DialogDescription>Ya aparece en la lista, en prueba.</DialogDescription>
      </DialogHeader>
      <dl className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-4 gap-y-2 rounded-lg border p-4 text-sm">
        <dt className="text-muted-foreground">Clínica</dt>
        <dd className="text-right font-medium">
          {clinic.name}
          <span className="block font-mono text-xs font-normal text-muted-foreground">{clinic.slug}</span>
        </dd>
        <dt className="text-muted-foreground">Invitación enviada a</dt>
        <dd className="text-right font-medium wrap-anywhere">{clinic.adminEmail}</dd>
        <dt className="text-muted-foreground">Vale hasta</dt>
        <dd className="text-right font-medium">{dateLabel(clinic.invitationExpiresAt)}</dd>
      </dl>
      <DialogFooter>
        <Button onClick={onDone}>Listo</Button>
      </DialogFooter>
    </div>
  );
}
