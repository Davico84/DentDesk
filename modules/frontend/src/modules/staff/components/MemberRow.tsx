import { motion } from "framer-motion";
import { ShieldCheck, ShieldOff, UserCheck, UserX } from "lucide-react";
import { Monogram } from "@/modules/core/components/Monogram";
import { ROLE_LABEL } from "@/modules/core/auth/roleLabel";
import { RowActionsMenu } from "@/modules/core/components/RowActionsMenu";
import type { MemberResponse } from "@/modules/core/services/generated/model";
import { ClinicalCapacityBadge } from "./ClinicalCapacityBadge";
import { MemberStatusBadge } from "./MemberStatusBadge";

/**
 * Una fila del personal: monograma, nombre + correo + capacidad clínica, rol, estado y las acciones de desactivar o
 * reactivar y de retirar o restituir la capacidad clínica, en el menú de la fila. Sin acciones sobre la propia fila ni
 * sobre un administrador (spec staff); las confirmaciones las abre el padre. A un miembro inactivo no se le ofrece el
 * retiro: ya no puede firmar.
 */
export function MemberRow({
  member,
  isSelf,
  onToggleStatus,
  onToggleCapacity,
}: {
  member: MemberResponse;
  isSelf: boolean;
  onToggleStatus: (member: MemberResponse) => void;
  onToggleCapacity: (member: MemberResponse) => void;
}) {
  const active = member.status === "ACTIVE";
  const manageable = !isSelf && member.role === "MEMBER";
  const revoked = member.clinicalCapacity?.state === "REVOKED";
  const name = member.fullName ?? member.email ?? "";
  return (
    <motion.li
      layout="position"
      initial={{ opacity: 0, y: -8 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0 }}
      transition={{ type: "spring", stiffness: 500, damping: 32, mass: 0.5 }}
      className="flex items-center gap-x-4 px-4 py-3"
    >
      <Monogram name={name} tone={active ? "primary" : "secondary"} className="size-10" />
      <div className="min-w-0 flex-1">
        <div className="flex items-center gap-2">
          <span className={["truncate font-medium", active ? "" : "text-muted-foreground"].join(" ")}>{name}</span>
          {isSelf ? <span className="text-xs text-muted-foreground">(tú)</span> : null}
        </div>
        <span className="block truncate text-xs text-muted-foreground">{member.email}</span>
        <span className="mt-1 block">
          <ClinicalCapacityBadge capacity={member.clinicalCapacity} />
          {member.clinicalCapacity?.copNumber ? (
            <span className="ml-2 text-xs text-muted-foreground">COP {member.clinicalCapacity.copNumber}</span>
          ) : null}
        </span>
      </div>
      <span className="hidden w-28 text-sm text-muted-foreground sm:block">
        {member.role ? ROLE_LABEL[member.role] : ""}
      </span>
      <span className="sm:w-20"><MemberStatusBadge status={member.status} /></span>
      {/* Columna de ancho fijo: rol y estado quedan alineados aunque la fila no tenga acciones. */}
      <div className="flex w-11 justify-end">
        {manageable ? (
          <RowActionsMenu
            label={`Acciones de ${name}`}
            actions={[
              ...(active
                ? [
                    revoked
                      ? { label: "Restituir capacidad clínica", icon: ShieldCheck, onSelect: () => onToggleCapacity(member) }
                      : { label: "Retirar capacidad clínica", icon: ShieldOff, onSelect: () => onToggleCapacity(member) },
                  ]
                : []),
              active
                ? { label: "Desactivar", icon: UserX, onSelect: () => onToggleStatus(member) }
                : { label: "Reactivar", icon: UserCheck, onSelect: () => onToggleStatus(member) },
            ]}
          />
        ) : null}
      </div>
    </motion.li>
  );
}
