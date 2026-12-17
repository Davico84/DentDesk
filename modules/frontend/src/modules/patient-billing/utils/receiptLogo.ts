export interface ReceiptLogo {
  dataUrl: string;
  format: "PNG" | "JPEG";
}

/** Cuánto se espera al servidor del logo antes de emitir la constancia sin él (el logo). */
export const LOGO_TIMEOUT_MS = 3_000;

/** El formato se lee de los primeros bytes, no del `Content-Type`: el PDF solo admite PNG y JPEG. */
function imageFormat(bytes: Uint8Array): ReceiptLogo["format"] | null {
  if (bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47) return "PNG";
  if (bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return "JPEG";
  return null;
}

function toBase64(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}

/**
 * Logo de la clínica para el PDF, o `null` si no hay, no se puede leer o tarda (add-patient-billing D6): es una URL
 * externa y su servidor puede negar la lectura. La constancia sale igual, solo con el nombre.
 *
 * `no-store`: el mismo logo ya se mostró en la app con un `<img>`, y reusar esa respuesta de la caché (pedida sin CORS)
 * haría fallar la lectura aunque el servidor la permita.
 */
export async function loadReceiptLogo(url: string | null): Promise<ReceiptLogo | null> {
  if (!url) return null;
  const abort = new AbortController();
  const timer = setTimeout(() => abort.abort(), LOGO_TIMEOUT_MS);
  try {
    const response = await fetch(url, { mode: "cors", credentials: "omit", cache: "no-store", signal: abort.signal });
    if (!response.ok) return null;
    const bytes = new Uint8Array(await response.arrayBuffer());
    const format = imageFormat(bytes);
    return format ? { format, dataUrl: `data:image/${format.toLowerCase()};base64,${toBase64(bytes)}` } : null;
  } catch {
    return null;
  } finally {
    clearTimeout(timer);
  }
}
