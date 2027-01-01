import type { SubscriptionPlanResponse } from "@/modules/core/services/generated/model";
import { StatusBadge } from "@/modules/core/components/StatusBadge";
import { Button } from "@/modules/core/ui/button";
import { formatPen } from "@/modules/core/utils/money";

/** Un plan: nombre, si se ofrece y su precio de lista mensual, o que todavía no tiene precio. */
export function PlanPriceRow({
  plan,
  onEdit,
}: {
  plan: SubscriptionPlanResponse;
  onEdit: (plan: SubscriptionPlanResponse) => void;
}) {
  return (
    <li className="flex flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3.5">
      <div className="min-w-0 flex-1">
        <p className="flex items-center gap-2 font-medium">
          {plan.name}
          {plan.active ? null : <StatusBadge tone="muted" label="No se ofrece" />}
        </p>
        <p className="font-mono text-xs text-muted-foreground">{plan.code}</p>
      </div>
      <p className="text-right tabular-nums">
        {plan.listPrice != null ? (
          <>
            <span className="font-semibold">{formatPen(plan.listPrice)}</span>
            <span className="text-sm text-muted-foreground"> al mes</span>
          </>
        ) : (
          <span className="text-sm text-muted-foreground">Sin precio todavía</span>
        )}
      </p>
      <Button variant="outline" size="sm" onClick={() => onEdit(plan)}>
        {plan.listPrice != null ? "Cambiar precio" : "Fijar precio"}
      </Button>
    </li>
  );
}
