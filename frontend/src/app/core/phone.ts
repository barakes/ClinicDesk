// Phones come from the server as digits starting with 972 (as WhatsApp wants them).
// People read them the Israeli way: 050-123-4567, 04-812-3456.

export function showPhone(digits: string): string {
  if (!/^972\d{8,9}$/.test(digits)) return digits;
  const local = '0' + digits.slice(3);
  // A mobile or 07X: 3 + 3 + 4. A landline: 2 + 3 + 4.
  return local.length === 10
    ? `${local.slice(0, 3)}-${local.slice(3, 6)}-${local.slice(6)}`
    : `${local.slice(0, 2)}-${local.slice(2, 5)}-${local.slice(5)}`;
}

/** The same check the server makes, so a mistake shows before sending. */
export function looksLikeIsraeliPhone(typed: string): boolean {
  let digits = typed.replace(/[\s\-().]/g, '');
  if (digits.startsWith('+')) digits = digits.slice(1);
  if (!/^\d+$/.test(digits)) return false;
  if (digits.startsWith('0')) digits = '972' + digits.slice(1);
  return /^972([57]\d{8}|[23489]\d{7})$/.test(digits);
}
