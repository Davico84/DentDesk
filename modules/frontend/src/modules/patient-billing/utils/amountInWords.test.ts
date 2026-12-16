import { describe, expect, it } from "vitest";
import { amountInWords } from "./amountInWords";

describe("amountInWords", () => {
  it.each([
    [0.5, "cero con 50/100 soles"],
    [1, "uno con 00/100 soles"],
    [16, "dieciséis con 00/100 soles"],
    [29.99, "veintinueve con 99/100 soles"],
    [31, "treinta y uno con 00/100 soles"],
    [40, "cuarenta con 00/100 soles"],
    [100, "cien con 00/100 soles"],
    [101, "ciento uno con 00/100 soles"],
    [200, "doscientos con 00/100 soles"],
    [555.05, "quinientos cincuenta y cinco con 05/100 soles"],
    [1000, "mil con 00/100 soles"],
    [2090, "dos mil noventa con 00/100 soles"],
    [21000, "veintiún mil con 00/100 soles"],
    [31001, "treinta y un mil uno con 00/100 soles"],
    [100000, "cien mil con 00/100 soles"],
    [1000000, "un millón con 00/100 soles"],
    [99999999.99, "noventa y nueve millones novecientos noventa y nueve mil novecientos noventa y nueve con 99/100 soles"],
  ])("%d", (amount, words) => expect(amountInWords(amount)).toBe(words));
});
