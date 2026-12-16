import { CashRegister } from "@/modules/patient-billing/components/CashRegister";

/** Caja del día (solo ADMIN): hoja de composición; la lógica vive en `modules/patient-billing`. */
export function CashRegisterScreen() {
  return <CashRegister />;
}
