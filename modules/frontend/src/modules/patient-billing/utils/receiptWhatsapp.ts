import type { PatientResponse } from "@/modules/core/services/generated/model";
import { isMinor } from "@/modules/patients/schemas/patient";

/** Quién recibe la constancia: el paciente o, si es menor, su responsable (nunca el teléfono del menor). */
export function receiptPhone(patient: PatientResponse): string | undefined {
  return isMinor(patient.birthDate ?? "") ? patient.guardianPhone : patient.phone;
}

/**
 * Enlace al chat de WhatsApp con el texto escrito y sin enviar, o `null` si el teléfono no sirve: hace falta el código
 * de país (`+`) y entre 8 y 15 dígitos, y quedan fichas viejas sin él. El texto no nombra tratamientos ni montos.
 */
export function receiptWhatsappUrl(phone: string | undefined, clinicName: string): string | null {
  const value = phone?.trim() ?? "";
  if (!/^\+[\d\s().-]+$/.test(value)) return null;
  const digits = value.replace(/\D/g, "");
  if (digits.length < 8 || digits.length > 15) return null;
  const text = `Hola, te compartimos la constancia de tu pago en ${clinicName}.`;
  return `https://wa.me/${digits}?text=${encodeURIComponent(text)}`;
}
