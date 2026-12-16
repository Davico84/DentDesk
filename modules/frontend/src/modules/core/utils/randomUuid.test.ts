import { afterEach, describe, expect, it, vi } from "vitest";
import { randomUuid } from "./randomUuid";

const V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

describe("randomUuid", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("genera un UUID v4 distinto cada vez", () => {
    expect(randomUuid()).toMatch(V4);
    expect(randomUuid()).not.toBe(randomUuid());
  });

  it("también sin `crypto.randomUUID` (la app abierta por HTTP en la red local)", () => {
    const getRandomValues = crypto.getRandomValues.bind(crypto);
    vi.stubGlobal("crypto", { getRandomValues });
    expect(randomUuid()).toMatch(V4);
    expect(randomUuid()).not.toBe(randomUuid());
  });
});
