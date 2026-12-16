import { act, renderHook, waitFor } from "@testing-library/react";
import { http, HttpResponse } from "msw";
import { afterEach, beforeEach, expect, it } from "vitest";
import { server } from "@/test/mocks/server";
import { useBrandingStore } from "@/store/useBrandingStore";
import { useSessionStore } from "@/store/useSessionStore";
import { useBranding } from "./useBranding";

const enterClinic = (organizationId: number) =>
  useSessionStore.setState({ accessToken: "t", user: { id: 1, organizationId } as never, status: "authenticated" });

function reset() {
  localStorage.clear();
  useBrandingStore.getState().clear();
  useSessionStore.setState({ accessToken: null, user: null, status: "unauthenticated" });
}
beforeEach(reset);
afterEach(reset);

// La constancia de pago toma de aquí el logo y el color: los de otra clínica no pueden quedar ni un momento.
it("al cambiar de clínica suelta la marca anterior antes de que llegue la nueva", async () => {
  server.use(
    http.get("*/organizations/me/branding", () =>
      HttpResponse.json({ brandPreset: "INDIGO", logoUrl: "https://cdn.test/a.png" }),
    ),
  );
  enterClinic(1);
  renderHook(() => useBranding());
  await waitFor(() =>
    expect(useBrandingStore.getState()).toMatchObject({ logoUrl: "https://cdn.test/a.png", brandColor: "#4F46E5" }),
  );

  let answer = () => {};
  const pending = new Promise<void>((resolve) => (answer = resolve));
  server.use(
    http.get("*/organizations/me/branding", async () => {
      await pending;
      return HttpResponse.json({ brandPreset: "ROSE", logoUrl: "https://cdn.test/b.png" });
    }),
  );
  act(() => enterClinic(2));
  expect(useBrandingStore.getState()).toMatchObject({ logoUrl: null, brandColor: null });

  answer();
  await waitFor(() =>
    expect(useBrandingStore.getState()).toMatchObject({ logoUrl: "https://cdn.test/b.png", brandColor: "#BE123C" }),
  );
});
