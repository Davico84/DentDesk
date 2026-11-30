import type { LucideIcon } from "lucide-react";
import { MoreHorizontal } from "lucide-react";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from "@/modules/core/ui/dropdown-menu";

export interface RowAction {
  label: string;
  icon: LucideIcon;
  onSelect: () => void;
}

/**
 * Acciones secundarias de una fila de lista (editar, desactivar, retirar…) reunidas en un menú "⋯", para que el
 * contenido de la fila —nombre, estado, precio— sea lo que pesa. El disparador mide 44px (objetivo táctil mínimo) y
 * se nombra con `label` ("Acciones de María Ruiz"), así un lector de pantalla sabe de qué fila es. Las acciones que
 * merecen confirmación la piden quien llama, al elegirlas.
 */
export function RowActionsMenu({ label, actions }: { label: string; actions: RowAction[] }) {
  return (
    // No modal: una acción que abre un diálogo (confirmación, edición) no pelea con el foco atrapado del menú.
    <DropdownMenu modal={false}>
      <DropdownMenuTrigger
        aria-label={label}
        className="inline-flex size-11 shrink-0 items-center justify-center rounded-xl text-muted-foreground transition-colors hover:bg-muted hover:text-foreground focus-visible:outline-hidden focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 data-[state=open]:bg-muted data-[state=open]:text-foreground"
      >
        <MoreHorizontal className="size-5" aria-hidden="true" />
      </DropdownMenuTrigger>
      <DropdownMenuContent align="end" className="min-w-52">
        {actions.map(({ label: actionLabel, icon: Icon, onSelect }) => (
          <DropdownMenuItem key={actionLabel} onSelect={onSelect} className="min-h-11 cursor-pointer">
            <Icon aria-hidden="true" />
            {actionLabel}
          </DropdownMenuItem>
        ))}
      </DropdownMenuContent>
    </DropdownMenu>
  );
}
