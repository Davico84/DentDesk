const UNITS = [
  "cero", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece",
  "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve", "veinte", "veintiuno", "veintidós",
  "veintitrés", "veinticuatro", "veinticinco", "veintiséis", "veintisiete", "veintiocho", "veintinueve",
];
const TENS = ["", "", "", "treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa"];
const HUNDREDS = [
  "", "ciento", "doscientos", "trescientos", "cuatrocientos", "quinientos", "seiscientos", "setecientos", "ochocientos",
  "novecientos",
];

/** De 1 a 999. */
function belowThousand(value: number): string {
  if (value === 100) return "cien";
  const hundreds = HUNDREDS[Math.floor(value / 100)];
  const rest = value % 100;
  if (rest === 0) return hundreds;
  const tail =
    rest < 30 ? UNITS[rest] : TENS[Math.floor(rest / 10)] + (rest % 10 === 0 ? "" : ` y ${UNITS[rest % 10]}`);
  return hundreds ? `${hundreds} ${tail}` : tail;
}

/** "uno" pierde la "o" delante de "mil" y "millones": "veintiún mil", "treinta y un mil". */
const beforeNoun = (words: string) => words.replace(/veintiuno$/, "veintiún").replace(/uno$/, "un");

function integerInWords(value: number): string {
  if (value === 0) return UNITS[0];
  const millions = Math.floor(value / 1_000_000);
  const thousands = Math.floor(value / 1_000) % 1_000;
  const rest = value % 1_000;
  return [
    millions === 0 ? "" : millions === 1 ? "un millón" : `${beforeNoun(belowThousand(millions))} millones`,
    thousands === 0 ? "" : thousands === 1 ? "mil" : `${beforeNoun(belowThousand(thousands))} mil`,
    rest === 0 ? "" : belowThousand(rest),
  ]
    .filter(Boolean)
    .join(" ");
}

/** "doscientos con 50/100 soles": el monto en letras como se escribe en una constancia. Hasta 999 millones. */
export function amountInWords(amount: number): string {
  const cents = Math.round(amount * 100);
  return `${integerInWords(Math.floor(cents / 100))} con ${String(cents % 100).padStart(2, "0")}/100 soles`;
}
