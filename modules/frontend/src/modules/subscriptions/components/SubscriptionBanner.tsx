import { useMatch } from "react-router-dom";
import { calendarDateLabel } from "@/modules/core/utils/dateLabel";
import { PATHS } from "@/routes/paths";
import { useSubscriptionAccess, useSubscriptionDetail } from "../hooks/useSubscriptionApi";
import { SubscriptionNotice } from "./SubscriptionNotice";

/**
 * Aviso de la suscripción en toda la zona privada (add-subscriptions D9). En solo lectura lo ve todo el personal; el
 * vencimiento próximo y la gracia, solo el `ADMIN`. Si la consulta falla no muestra nada: quien bloquea es el servidor.
 * En la propia pantalla de suscripción no enlaza a ella, y solo queda el de solo lectura: el resto ya lo dice la tarjeta
 * de estado.
 */
export function SubscriptionBanner({ isAdmin }: { isAdmin: boolean }) {
  const access = useSubscriptionAccess();
  const detail = useSubscriptionDetail({ enabled: isAdmin });
  const onSubscriptionPage = useMatch(PATHS.SUBSCRIPTION) != null;

  if (access.data?.readOnly) {
    return (
      <SubscriptionNotice withLink={isAdmin && !onSubscriptionPage}>
        <strong className="font-semibold">La clínica está en solo lectura.</strong> Puedes consultar e imprimir todo,
        pero no registrar cambios. {isAdmin ? "Renueva la suscripción para continuar." : "Habla con el administrador de tu clínica."}
      </SubscriptionNotice>
    );
  }

  if (onSubscriptionPage) return null;
  const status = isAdmin ? detail.data?.status : undefined;
  if (status?.state === "GRACE") {
    return (
      <SubscriptionNotice withLink>
        <strong className="font-semibold">Tu suscripción venció el {calendarDateLabel(status.coveredUntil)}.</strong>{" "}
        Desde el {calendarDateLabel(status.readOnlyFrom)} la clínica quedará en solo lectura.
      </SubscriptionNotice>
    );
  }
  if (status?.expiresSoon) {
    return (
      <SubscriptionNotice withLink>
        <strong className="font-semibold">
          {status.state === "TRIAL" ? "Tu prueba gratis termina" : "Tu suscripción vence"} el{" "}
          {calendarDateLabel(status.coveredUntil)}.
        </strong>{" "}
        Si no se renueva, desde el {calendarDateLabel(status.readOnlyFrom)} la clínica quedará en solo lectura.
      </SubscriptionNotice>
    );
  }
  return null;
}
