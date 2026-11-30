/** Tono de la píldora: verde de éxito para lo vigente, apagado para lo que está fuera de uso. */
export type StatusTone = "success" | "muted";

const TONE = {
  success: { pill: "bg-success/10 text-success", dot: "bg-success" },
  muted: { pill: "bg-muted text-muted-foreground", dot: "bg-muted-foreground/60" },
} as const;

/**
 * Píldora de estado genérica (DESIGN.md §5, Badges): fondo tenue del color semántico, texto del mismo tono y un punto
 * que lo refuerza sin depender solo del color. No conoce ningún dominio: cada capacidad decide su etiqueta y su tono
 * (`MemberStatusBadge`, `ProcedureStatusBadge`).
 */
export function StatusBadge({ tone, label }: { tone: StatusTone; label: string }) {
  return (
    <span
      className={`inline-flex shrink-0 items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ${TONE[tone].pill}`}
    >
      <span className={`size-1.5 rounded-full ${TONE[tone].dot}`} aria-hidden="true" />
      {label}
    </span>
  );
}
