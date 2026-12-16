/** Descarga un archivo generado en el navegador, con su nombre. Primitivo genérico de `core`. */
export function downloadFile(file: File): void {
  const url = URL.createObjectURL(file);
  const link = document.createElement("a");
  link.href = url;
  link.download = file.name;
  document.body.append(link);
  link.click();
  link.remove();
  // No se revoca en el acto: algunos navegadores leen la URL después del clic.
  setTimeout(() => URL.revokeObjectURL(url), 60_000);
}
