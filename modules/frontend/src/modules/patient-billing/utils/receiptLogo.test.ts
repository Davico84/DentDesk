import { afterEach, describe, expect, it, vi } from "vitest";
import { http, HttpResponse } from "msw";
import { server } from "@/test/mocks/server";
import { loadReceiptLogo, LOGO_TIMEOUT_MS } from "./receiptLogo";

// Scenario "Logo de la clínica": con cualquier fallo la constancia sale sin logo (add-patient-billing D6).
const URL_LOGO = "https://cdn.test/logo";
const PNG = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 1, 2]);
const JPEG = new Uint8Array([0xff, 0xd8, 0xff, 0xe0]);

function serve(bytes: Uint8Array<ArrayBuffer>) {
  server.use(http.get(URL_LOGO, () => HttpResponse.arrayBuffer(bytes.buffer)));
}

describe("loadReceiptLogo", () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it("lee PNG y JPEG por su contenido", async () => {
    serve(PNG);
    expect(await loadReceiptLogo(URL_LOGO)).toEqual({ format: "PNG", dataUrl: "data:image/png;base64,iVBORwEC" });
    serve(JPEG);
    expect((await loadReceiptLogo(URL_LOGO))?.format).toBe("JPEG");
  });

  it("sin logo, con otro formato, con error o sin permiso de lectura, no hay logo", async () => {
    expect(await loadReceiptLogo(null)).toBeNull();
    serve(new TextEncoder().encode("<svg/>"));
    expect(await loadReceiptLogo(URL_LOGO)).toBeNull();
    server.use(http.get(URL_LOGO, () => new HttpResponse(null, { status: 404 })));
    expect(await loadReceiptLogo(URL_LOGO)).toBeNull();
    server.use(http.get(URL_LOGO, () => HttpResponse.error()));
    expect(await loadReceiptLogo(URL_LOGO)).toBeNull();
  });

  it("si tarda más de 3 s, se abandona", async () => {
    vi.useFakeTimers();
    vi.stubGlobal("fetch", (_url: string, { signal }: RequestInit) =>
      new Promise((_resolve, reject) => signal!.addEventListener("abort", () => reject(new Error("abortado")))),
    );
    const loading = loadReceiptLogo(URL_LOGO);
    await vi.advanceTimersByTimeAsync(LOGO_TIMEOUT_MS);
    expect(await loading).toBeNull();
  });
});
