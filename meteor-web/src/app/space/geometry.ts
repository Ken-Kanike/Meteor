import { BufferAttribute, BufferGeometry, IcosahedronGeometry, Vector3 } from 'three';

/** A small seeded generator, so the ship and the rocks look the same on every visit. */
export function seeded(seed: number): () => number {
  let s = seed >>> 0;
  return () => {
    s = (s + 0x6d2b79f5) >>> 0;
    let t = s;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

/** Texture units per world unit on the ship's panels. */
const PANEL_SCALE = 0.125;

/**
 * Projects panel UVs from the axis each triangle faces, so one panel texture covers every part of the ship at the
 * same scale.
 */
export function panelUvs(geometry: BufferGeometry): BufferGeometry {
  const g = geometry.index ? geometry.toNonIndexed() : geometry;
  const pos = g.getAttribute('position');
  const uv = new Float32Array(pos.count * 2);
  const [a, b, c] = [new Vector3(), new Vector3(), new Vector3()];
  for (let i = 0; i < pos.count; i += 3) {
    a.fromBufferAttribute(pos, i);
    b.fromBufferAttribute(pos, i + 1);
    c.fromBufferAttribute(pos, i + 2);
    const n = b.clone().sub(a).cross(c.clone().sub(a));
    const [x, y, z] = [Math.abs(n.x), Math.abs(n.y), Math.abs(n.z)];
    [a, b, c].forEach((v, k) => {
      const [s, t] = z > x && z > y ? [v.x, v.y] : y > x ? [v.x, v.z] : [v.y + 3, v.z];
      uv[(i + k) * 2] = s * PANEL_SCALE;
      uv[(i + k) * 2 + 1] = t * PANEL_SCALE;
    });
  }
  g.setAttribute('uv', new BufferAttribute(uv, 2));
  return g;
}

/** Skins a row of matching rings into a closed, flat-shaded solid. */
export function loft(rings: Vector3[][]): BufferGeometry {
  const out: number[] = [];
  const push = (...v: Vector3[]) => v.forEach((p) => out.push(p.x, p.y, p.z));
  const n = rings[0].length;
  for (let i = 0; i < rings.length - 1; i++) {
    for (let j = 0; j < n; j++) {
      const k = (j + 1) % n;
      push(
        rings[i][j],
        rings[i + 1][j],
        rings[i + 1][k],
        rings[i][j],
        rings[i + 1][k],
        rings[i][k],
      );
    }
  }
  const cap = (ring: Vector3[], flip: boolean) => {
    for (let j = 1; j < n - 1; j++) {
      push(ring[0], ring[flip ? j + 1 : j], ring[flip ? j : j + 1]);
    }
  };
  cap(rings[0], false);
  cap(rings[rings.length - 1], true);
  const g = new BufferGeometry();
  g.setAttribute('position', new BufferAttribute(new Float32Array(out), 3));
  g.computeVertexNormals();
  return panelUvs(g);
}

function hash(x: number, y: number, z: number): number {
  const s = Math.sin(x * 127.1 + y * 311.7 + z * 74.7) * 43758.5453;
  return s - Math.floor(s);
}

function noise(x: number, y: number, z: number): number {
  const [i, j, k] = [Math.floor(x), Math.floor(y), Math.floor(z)];
  const s = (t: number) => t * t * (3 - 2 * t);
  const [u, v, w] = [s(x - i), s(y - j), s(z - k)];
  const mix = (a: number, b: number, t: number) => a + (b - a) * t;
  const edge = (dy: number, dz: number) =>
    mix(hash(i, j + dy, k + dz), hash(i + 1, j + dy, k + dz), u);
  return mix(mix(edge(0, 0), edge(1, 0), v), mix(edge(0, 1), edge(1, 1), v), w);
}

/** A lumpy, cratered rock of radius about one. */
export function rock(detail: number, seed: number): BufferGeometry {
  const g = new IcosahedronGeometry(1, detail);
  const pos = g.getAttribute('position');
  const random = seeded(seed);
  const craters = Array.from({ length: 11 }, () => ({
    at: new Vector3(random() - 0.5, random() - 0.5, random() - 0.5).normalize(),
    size: 0.16 + random() * 0.32,
  }));
  const stretch = new Vector3(0.8 + random() * 0.5, 0.7 + random() * 0.35, 0.8 + random() * 0.4);
  const p = new Vector3();
  for (let i = 0; i < pos.count; i++) {
    p.fromBufferAttribute(pos, i).normalize();
    let r = 0.72;
    for (let o = 0, f = 1.4, a = 0.42; o < 5; o++, f *= 2.1, a *= 0.5) {
      const ridge = 1 - Math.abs(noise(p.x * f + seed, p.y * f + seed * 2, p.z * f - seed) * 2 - 1);
      r += ridge * a * 0.62;
    }
    for (const c of craters) {
      const d = p.distanceTo(c.at) / c.size;
      if (d < 1) r -= (1 - d * d) * c.size * 0.42;
      else if (d < 1.25) r += (1.25 - d) * 0.1 * c.size;
    }
    p.multiplyScalar(r).multiply(stretch);
    pos.setXYZ(i, p.x, p.y, p.z);
  }
  g.computeVertexNormals();
  return g;
}
