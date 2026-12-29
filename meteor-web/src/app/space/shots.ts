/** Where the planet and the ship sit in one framing, in world units in front of a fixed camera. */
export interface Shot {
  earth: [x: number, y: number, z: number, radius: number];
  ship: [x: number, y: number, z: number];
  /** Pitch, yaw and roll in radians. The ship's nose points away from the camera at zero. */
  turn: [pitch: number, yaw: number, roll: number];
}

export type ShotName = 'hero' | 'sign';

/** Wide framings. {@link portrait} moves them clear of the text on phones. */
export const SHOTS: Record<ShotName, Shot> = {
  hero: { earth: [-10, 38, -120, 43], ship: [6.9, -2.1, -34], turn: [0.42, -0.86, 0.22] },
  sign: { earth: [-34, -40, -120, 48], ship: [-9.4, 6.6, -58], turn: [0.28, -0.72, 0.34] },
};

const mix = (a: number, b: number, t: number) => a + (b - a) * t;

export function blend(a: Shot, b: Shot, t: number): Shot {
  const each = <T extends number[]>(x: T, y: T) => x.map((v, i) => mix(v, y[i], t)) as T;
  return { earth: each(a.earth, b.earth), ship: each(a.ship, b.ship), turn: each(a.turn, b.turn) };
}

/** Pulls a framing in from the sides for tall, narrow screens. */
export function portrait(shot: Shot, aspect: number): Shot {
  if (aspect >= 1.25) {
    return shot;
  }
  const squeeze = Math.max(aspect / 1.6, 0.26);
  const [x, y, z, r] = shot.earth;
  const [sx, sy, sz] = shot.ship;
  return {
    ...shot,
    earth: [x * squeeze, y * 1.04 + (y > 0 ? 13 : 0), z * 1.05, r * mix(0.62, 1, squeeze)],
    ship: [sx * squeeze, sy - 6.6, sz * mix(1.85, 1, aspect / 1.25)],
  };
}
