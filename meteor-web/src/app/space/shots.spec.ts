import { SHOTS, blend, portrait } from './shots';

describe('background framings', () => {
  it('eases from one framing to the other', () => {
    expect(blend(SHOTS.hero, SHOTS.sign, 0)).toEqual(SHOTS.hero);
    expect(blend(SHOTS.hero, SHOTS.sign, 1).ship[0]).toBeCloseTo(SHOTS.sign.ship[0]);
  });

  it('keeps the ship near the middle on phones and leaves wide screens alone', () => {
    expect(portrait(SHOTS.hero, 1.7)).toEqual(SHOTS.hero);
    expect(Math.abs(portrait(SHOTS.hero, 0.46).ship[0])).toBeLessThan(3);
  });
});
