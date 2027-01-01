/** Esqueleto de la lista de clínicas, mismo patrón que la lista del personal. */
export function ClinicListSkeleton() {
  return (
    <ul className="divide-y" aria-hidden="true">
      {Array.from({ length: 5 }).map((_, i) => (
        <li key={i} className="flex items-center gap-4 px-4 py-4">
          <div className="flex-1 space-y-2">
            <div className="h-3.5 w-44 animate-pulse rounded bg-muted motion-reduce:animate-none" />
            <div className="h-2.5 w-28 animate-pulse rounded bg-muted motion-reduce:animate-none" />
          </div>
          <div className="h-5 w-20 animate-pulse rounded-full bg-muted motion-reduce:animate-none" />
          <div className="hidden h-3.5 w-24 animate-pulse rounded bg-muted motion-reduce:animate-none sm:block" />
        </li>
      ))}
    </ul>
  );
}
