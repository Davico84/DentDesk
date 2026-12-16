/** "28 jul 2026" a partir de un instante ISO 8601 (para una fecha sin hora, `calendarDateLabel`). Primitivo genérico de `core`. */
export function dateLabel(iso: string | undefined): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return new Intl.DateTimeFormat("es-PE", { day: "numeric", month: "short", year: "numeric" }).format(date);
}

/**
 * "26 oct 2026" a partir de una fecha calendario (`YYYY-MM-DD`). Se formatea en UTC a propósito: la fecha
 * no tiene hora, y leerla en la zona del navegador la correría un día hacia atrás en América.
 */
export function calendarDateLabel(date: string | null | undefined): string {
  if (!date) return "";
  const parsed = new Date(`${date}T00:00:00Z`);
  if (Number.isNaN(parsed.getTime())) return "";
  return new Intl.DateTimeFormat("es-PE", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" }).format(
    parsed,
  );
}

/** "26 de octubre de 2026" a partir de una fecha calendario, para documentos. En UTC, como `calendarDateLabel`. */
export function longCalendarDateLabel(date: string): string {
  const parsed = new Date(`${date}T00:00:00Z`);
  if (Number.isNaN(parsed.getTime())) return "";
  return new Intl.DateTimeFormat("es-PE", { day: "numeric", month: "long", year: "numeric", timeZone: "UTC" }).format(parsed);
}
