/** Esqueleto de carga del tarifario y de los tratamientos. Mismo patrón que `StaffListSkeleton`. */
export function TreatmentsListSkeleton() {
  return (
    <ul className="divide-y" aria-hidden="true">
      {Array.from({ length: 4 }).map((_, i) => (
        <li key={i} className="flex items-center gap-4 px-4 py-3">
          <div className="flex-1 space-y-2">
            <div className="h-3.5 w-48 animate-pulse rounded bg-muted motion-reduce:animate-none" />
            <div className="h-2.5 w-28 animate-pulse rounded bg-muted motion-reduce:animate-none" />
          </div>
          <div className="h-4 w-16 animate-pulse rounded bg-muted motion-reduce:animate-none" />
        </li>
      ))}
    </ul>
  );
}
