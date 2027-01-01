import { Link } from "react-router-dom";
import { ChevronRight } from "lucide-react";
import type { PlatformOrganizationSubscriptionResponse } from "@/modules/core/services/generated/model";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { cn } from "@/modules/core/utils/cn";
import { stateBadge } from "@/modules/subscriptions/utils/subscriptionDisplay";
import { platformClinicPath } from "@/routes/paths";
import { remainingLabel } from "../utils/platformDisplay";

/** Una clínica de la lista: nombre y `slug`, estado, último día cubierto y días. Toda la fila lleva al detalle. */
export function ClinicRow({ clinic }: { clinic: PlatformOrganizationSubscriptionResponse }) {
  const badge = stateBadge(clinic.status);
  const overdue = clinic.status.daysLeft < 0;
  return (
    <li>
      <Link
        to={platformClinicPath(clinic.organizationId)}
        className={cn(
          "grid grid-cols-[minmax(0,1fr)_auto] items-center gap-x-4 gap-y-1 px-4 py-3.5 transition-colors",
          "sm:grid-cols-[minmax(0,1fr)_8rem_9rem_10rem_1rem]",
          "hover:bg-muted/60 focus-visible:bg-muted/60 focus-visible:outline-hidden focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-ring",
        )}
      >
        <span className="min-w-0">
          <span className="block truncate font-medium">{clinic.name}</span>
          <span className="block truncate font-mono text-xs text-muted-foreground">{clinic.slug}</span>
        </span>
        <span className="justify-self-end sm:justify-self-start">
          <StatusBadge tone={badge.tone} label={badge.label} />
        </span>
        <span className="text-sm tabular-nums text-muted-foreground sm:text-foreground">
          <span className="sm:hidden">Cubierta hasta </span>
          {calendarDateLabel(clinic.status.coveredUntil)}
        </span>
        <span
          className={cn(
            "justify-self-end text-sm font-medium tabular-nums sm:justify-self-start",
            overdue && "text-destructive",
          )}
        >
          {remainingLabel(clinic.status.daysLeft)}
        </span>
        <ChevronRight aria-hidden className="hidden size-4 text-muted-foreground sm:block" />
      </Link>
    </li>
  );
}
