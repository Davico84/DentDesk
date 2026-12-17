import { cn } from "@/modules/core/utils/cn";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { describeBalance } from "../utils/billingDisplay";

/** Saldo del paciente en palabras ("Debe", "A favor", "Al día") y en soles: nunca un número con signo que interpretar. */
export function AccountBalance({ balance }: { balance: number }) {
  const { state, label, amount } = describeBalance(balance);
  return (
    <div role="group" aria-label="Saldo">
      <p className="text-sm text-muted-foreground">{label}</p>
      <p className={cn("font-mono text-3xl font-semibold tabular-nums", state === "CREDIT" && "text-success")}>
        {formatPen(amount)}
      </p>
    </div>
  );
}
