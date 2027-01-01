/** Esqueleto del detalle de una clínica: cabecera, cinta y tres periodos. */
export function ClinicDetailSkeleton() {
  return (
    <div className="flex flex-col gap-6" aria-hidden="true">
      <div className="space-y-2">
        <div className="h-6 w-56 animate-pulse rounded bg-muted motion-reduce:animate-none" />
        <div className="h-3 w-32 animate-pulse rounded bg-muted motion-reduce:animate-none" />
      </div>
      <div className="h-9 w-full animate-pulse rounded-lg bg-muted motion-reduce:animate-none" />
      <div className="space-y-3 rounded-2xl border p-4">
        {Array.from({ length: 3 }).map((_, i) => (
          <div key={i} className="h-10 w-full animate-pulse rounded bg-muted motion-reduce:animate-none" />
        ))}
      </div>
    </div>
  );
}
