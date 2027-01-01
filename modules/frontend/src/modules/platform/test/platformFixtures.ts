import type {
  PlatformOrganizationSubscriptionResponse,
  PlatformSubscriptionDetailResponse,
  PlatformSubscriptionPeriodResponse,
  SubscriptionPlanResponse,
  SubscriptionStatusResponse,
} from "@/modules/core/services/generated/model";

export const PLATFORM_SESSION = {
  accessToken: "plataforma",
  email: "root@dentdesk.test",
  sessionExpiresAt: "2027-01-04T23:00:00Z",
};

export function status(overrides: Partial<SubscriptionStatusResponse> = {}): SubscriptionStatusResponse {
  return {
    state: "ACTIVE",
    trialEndsOn: "2026-11-13",
    coveredUntil: "2027-01-28",
    readOnlyFrom: "2027-02-05",
    daysLeft: 24,
    expiresSoon: false,
    planCode: "BASIC",
    planName: "Básico",
    ...overrides,
  };
}

export const CLINICS: PlatformOrganizationSubscriptionResponse[] = [
  {
    organizationId: 3,
    name: "Dental Lima Sur",
    slug: "dental-lima-sur",
    status: status({ state: "READ_ONLY", coveredUntil: "2026-12-02", readOnlyFrom: "2026-12-10", daysLeft: -33 }),
  },
  {
    organizationId: 7,
    name: "Sonrisa Norte",
    slug: "sonrisa-norte",
    status: status({ state: "GRACE", coveredUntil: "2026-12-28", readOnlyFrom: "2027-01-05", daysLeft: -7 }),
  },
  { organizationId: 2, name: "Diente Roto", slug: "diente-roto", status: status({ state: "TRIAL", daysLeft: 16 }) },
];

export function period(overrides: Partial<PlatformSubscriptionPeriodResponse>): PlatformSubscriptionPeriodResponse {
  return {
    id: 1,
    kind: "PAYMENT",
    planCode: "BASIC",
    planName: "Básico",
    coversFrom: "2026-11-14",
    coversUntil: "2026-12-13",
    amount: 120,
    months: 1,
    transferredOn: "2026-11-12",
    operationNumber: "00123456",
    registeredAt: "2026-11-12T15:00:00Z",
    registeredByName: "Root",
    ...overrides,
  };
}

/** Sonrisa Norte: un pago anulado, un pago vigente y una cortesía (la última vigente), del más reciente al más antiguo. */
export const SONRISA_DETAIL: PlatformSubscriptionDetailResponse = {
  organizationId: 7,
  name: "Sonrisa Norte",
  slug: "sonrisa-norte",
  status: CLINICS[1].status,
  periods: [
    period({
      id: 31,
      kind: "COURTESY",
      coversFrom: "2026-12-14",
      coversUntil: "2026-12-28",
      amount: undefined,
      months: undefined,
      operationNumber: undefined,
      transferredOn: undefined,
      planCode: undefined,
      planName: undefined,
      reason: "Extensión por migración de datos",
    }),
    period({ id: 30 }),
    period({
      id: 29,
      operationNumber: "00999999",
      annulment: { reason: "Era de otra clínica", annulledAt: "2026-11-12T16:00:00Z" },
    }),
  ],
};

export const PLANS: SubscriptionPlanResponse[] = [
  { code: "BASIC", name: "Básico", listPrice: 120, active: true, modules: [] },
];
