/** Esqueleto de la pantalla de suscripción: la tarjeta de estado y la de cómo pagar. */
export function SubscriptionSkeleton() {
  return (
    <div role="status" aria-label="Cargando la suscripción" className="flex flex-col gap-6">
      <div className="h-48 animate-pulse rounded-2xl bg-muted motion-reduce:animate-none" />
      <div className="h-40 animate-pulse rounded-2xl bg-muted motion-reduce:animate-none" />
    </div>
  );
}
