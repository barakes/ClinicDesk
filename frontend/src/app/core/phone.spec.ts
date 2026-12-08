import { looksLikeIsraeliPhone, showPhone } from './phone';

describe('phones', () => {
  it('are shown the Israeli way', () => {
    expect(showPhone('972501234567')).toBe('050-123-4567');
    expect(showPhone('97248123456')).toBe('04-812-3456');
    expect(showPhone('972771234567')).toBe('077-123-4567');
  });

  it('are checked as the server checks them', () => {
    for (const ok of [
      '050-1234567',
      '0501234567',
      '+972 50-123-4567',
      '04-8123456',
      '077 123 4567',
    ]) {
      expect(looksLikeIsraeliPhone(ok), ok).toBe(true);
    }
    for (const bad of [
      '',
      '123',
      '050123456',
      '05012345678',
      '+1 212 555 0100',
      '050-12a4567',
      '05-1234567',
    ]) {
      expect(looksLikeIsraeliPhone(bad), bad).toBe(false);
    }
  });
});
