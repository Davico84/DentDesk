import { useState } from "react";
import { Link } from "react-router-dom";
import { Plus, Printer } from "lucide-react";
import { HintTooltip } from "@/modules/core/components/HintTooltip";
import { Button } from "@/modules/core/ui/button";
import { buttonVariants } from "@/modules/core/ui/button-variants";
import { ConfirmDialog } from "@/modules/core/ui/confirm-dialog";
import type { TreatmentPlanItemResponse, TreatmentPlanResponse } from "@/modules/core/services/generated/model";
import { getUserFriendlyError } from "@/modules/core/utils/apiError";
import { calendarDateLabel } from "@/modules/staff/utils/clinicalCapacityDisplay";
import { RegisterTreatmentDialog } from "@/modules/treatments/components/RegisterTreatmentDialog";
import type { LocationKind } from "@/modules/treatments/schemas/treatment";
import { formatPen } from "@/modules/treatments/utils/treatmentDisplay";
import { treatmentPlanBudgetPath } from "@/routes/paths";
import {
  useAbandonPlan,
  useAcceptPlan,
  useAnnulPlan,
  useCreatePlan,
  useFinalizePlan,
  usePresentPlan,
  useRemovePlanItem,
} from "../hooks/useTreatmentPlansApi";
import { canPrintBudget, planActions } from "../utils/planDisplay";
import { PlanItemDialog } from "./PlanItemDialog";
import { PlanItemRow } from "./PlanItemRow";
import { PlanProgressSummary } from "./PlanProgressSummary";
import { PlanReasonDialog } from "./PlanReasonDialog";
import { TreatmentPlanStatusBadge } from "./TreatmentPlanStatusBadge";

/**
 * Un plan de tratamiento con su presupuesto original y las acciones que admite su estado (design.md D8): en borrador se
 * editan los ítems y se presenta; presentado se acepta o se anula; en curso se realizan los ítems y se finaliza o se
 * abandona; cerrado (anulado o abandonado) se puede copiar a un plan nuevo si no hay otro vivo.
 */
export function TreatmentPlanCard({
  patientId,
  plan,
  canCopy,
}: {
  patientId: number;
  plan: TreatmentPlanResponse;
  canCopy: boolean;
}) {
  const block = plan.blocks[0];
  const items = block?.items ?? [];
  const actions = planActions(plan.status);
  const present = usePresentPlan(patientId, plan.id);
  const accept = useAcceptPlan(patientId, plan.id);
  const annul = useAnnulPlan(patientId, plan.id);
  const finalize = useFinalizePlan(patientId, plan.id);
  const abandon = useAbandonPlan(patientId, plan.id);
  const removeItem = useRemovePlanItem(patientId, plan.id);
  const copy = useCreatePlan(patientId);
  const [itemDialog, setItemDialog] = useState<{ open: boolean; item: TreatmentPlanItemResponse | null }>({
    open: false,
    item: null,
  });
  const [realizing, setRealizing] = useState<TreatmentPlanItemResponse | null>(null);
  const [confirm, setConfirm] = useState<"accept" | "finalize" | null>(null);
  const [closing, setClosing] = useState<"annul" | "abandon" | null>(null);
  const pending = items.filter((i) => i.progress === "PENDIENTE").length;
  // Copiar solo si hay algo que rehacer: todo el anulado, o lo pendiente del abandonado (design.md D6).
  const copyable = plan.status === "ABANDONADO" ? pending : items.length;

  return (
    <section className="flex flex-col gap-4 rounded-2xl border bg-card p-5 shadow-xs" aria-label="Plan de tratamiento">
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex flex-col gap-1">
          <div className="flex items-center gap-2">
            <h2 className="text-lg font-semibold">Plan del {calendarDateLabel(plan.createdAt.slice(0, 10))}</h2>
            <TreatmentPlanStatusBadge status={plan.status} />
          </div>
          {block?.acceptedAt && block.signer ? (
            <p className="text-xs text-muted-foreground">
              Aceptado el {calendarDateLabel(block.acceptedAt.slice(0, 10))} · {block.signer.fullName}
            </p>
          ) : null}
          {plan.closeReason ? <p className="text-sm text-muted-foreground">Motivo: {plan.closeReason}</p> : null}
        </div>
        <div className="flex flex-wrap gap-2">
          {/* Utilidad, no acción de estado: va primero y en `ghost`, para no pesar como Finalizar o Abandonar. Navega a
              la hoja del presupuesto; el que imprime es el botón de esa hoja. */}
          {canPrintBudget(plan.status) ? (
            <Link
              to={treatmentPlanBudgetPath(patientId, plan.id)}
              className={buttonVariants({ variant: "ghost" })}
            >
              <Printer className="mr-2 size-4" aria-hidden="true" />
              Presupuesto
            </Link>
          ) : null}
          {actions.present ? (
            <Button onClick={() => present.mutate(undefined)} disabled={present.isPending || items.length === 0}>
              Presentar
            </Button>
          ) : null}
          {actions.accept ? <Button onClick={() => setConfirm("accept")}>Registrar aceptación</Button> : null}
          {actions.finalize ? (
            pending > 0 ? (
              <HintTooltip content={`Faltan ${pending} ítems por realizar`} triggerDisabled>
                <Button disabled>Finalizar</Button>
              </HintTooltip>
            ) : (
              <Button onClick={() => setConfirm("finalize")}>Finalizar</Button>
            )
          ) : null}
          {actions.annul ? (
            <Button variant="outline" onClick={() => setClosing("annul")}>
              Anular
            </Button>
          ) : null}
          {actions.abandon ? (
            <Button variant="outline" onClick={() => setClosing("abandon")}>
              Abandonar
            </Button>
          ) : null}
          {actions.copy && canCopy && copyable > 0 ? (
            <Button variant="outline" onClick={() => copy.mutate(plan.id)} disabled={copy.isPending}>
              Copiar a un plan nuevo
            </Button>
          ) : null}
        </div>
      </header>

      {plan.approvedAmount !== undefined && plan.approvedAmount !== null ? <PlanProgressSummary plan={plan} /> : null}

      <div className="overflow-hidden rounded-xl border">
        {items.length === 0 ? (
          <p className="px-4 py-6 text-center text-sm text-muted-foreground">
            El presupuesto no tiene ítems todavía.
          </p>
        ) : (
          <ul className="divide-y" aria-label="Ítems del presupuesto">
            {items.map((item) => (
              <PlanItemRow
                key={item.id}
                item={item}
                editable={actions.editItems}
                canRealize={actions.realize}
                onEdit={() => setItemDialog({ open: true, item })}
                onRemove={() => removeItem.mutate(item.id)}
                onRealize={() => setRealizing(item)}
              />
            ))}
          </ul>
        )}
        <div className="flex items-center justify-between gap-3 border-t bg-muted/30 px-4 py-3 text-sm">
          {actions.editItems ? (
            <Button variant="ghost" size="sm" onClick={() => setItemDialog({ open: true, item: null })}>
              <Plus className="mr-1 size-4" aria-hidden="true" />
              Agregar ítem
            </Button>
          ) : (
            <span />
          )}
          <span>
            Total: <span className="font-mono font-semibold tabular-nums">{formatPen(block?.total ?? 0)}</span>
          </span>
        </div>
      </div>

      {actions.editItems ? (
        <PlanItemDialog
          patientId={patientId}
          planId={plan.id}
          item={itemDialog.item}
          open={itemDialog.open}
          onOpenChange={(open) => setItemDialog((current) => ({ ...current, open }))}
        />
      ) : null}
      {realizing ? (
        <RegisterTreatmentDialog
          patientId={patientId}
          planItem={{
            id: realizing.id,
            procedureId: realizing.procedureId,
            procedureName: realizing.procedureName,
            locationKind: realizing.locationKind as LocationKind,
            teeth: realizing.teeth,
            surfaces: realizing.surfaces,
            price: realizing.price,
          }}
          open
          onOpenChange={(open) => (open ? null : setRealizing(null))}
        />
      ) : null}
      <ConfirmDialog
        open={confirm === "accept"}
        onOpenChange={(open) => (open ? null : setConfirm(null))}
        title="¿Registrar la aceptación del paciente?"
        description={`El paciente aceptó el presupuesto por ${formatPen(block?.total ?? 0)}. Queda firmado con tu credencial y el monto aprobado ya no cambia.`}
        confirmLabel="Registrar aceptación"
        onConfirm={() => accept.mutate(undefined, { onSettled: () => setConfirm(null) })}
        pending={accept.isPending}
      />
      <ConfirmDialog
        open={confirm === "finalize"}
        onOpenChange={(open) => (open ? null : setConfirm(null))}
        title="¿Finalizar el plan?"
        description="Todos los ítems están realizados. El plan queda cerrado en el historial."
        confirmLabel="Finalizar"
        onConfirm={() => finalize.mutate(undefined, { onSettled: () => setConfirm(null) })}
        pending={finalize.isPending}
      />
      <PlanReasonDialog
        open={closing === "annul"}
        onOpenChange={(open) => (open ? null : setClosing(null))}
        title="¿Anular el plan?"
        description="Queda en el historial; puedes copiar sus ítems a un plan nuevo."
        confirmLabel="Anular"
        required={false}
        pending={annul.isPending}
        error={annul.isError ? getUserFriendlyError(annul.error) : ""}
        onConfirm={(reason) => annul.mutate(reason || undefined, { onSuccess: () => setClosing(null) })}
      />
      <PlanReasonDialog
        open={closing === "abandon"}
        onOpenChange={(open) => (open ? null : setClosing(null))}
        title="¿Abandonar el plan?"
        description="Los ítems pendientes quedan como históricos y el paciente puede tener un plan nuevo."
        confirmLabel="Abandonar"
        required
        pending={abandon.isPending}
        error={abandon.isError ? getUserFriendlyError(abandon.error) : ""}
        onConfirm={(reason) => abandon.mutate(reason, { onSuccess: () => setClosing(null) })}
      />
    </section>
  );
}
