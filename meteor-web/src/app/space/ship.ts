import {
  AdditiveBlending,
  BoxGeometry,
  BufferGeometry,
  CanvasTexture,
  Color,
  CylinderGeometry,
  DoubleSide,
  Group,
  LatheGeometry,
  Matrix4,
  Mesh,
  MeshBasicMaterial,
  MeshPhysicalMaterial,
  MeshStandardMaterial,
  PointLight,
  RepeatWrapping,
  SRGBColorSpace,
  ShaderMaterial,
  SphereGeometry,
  Sprite,
  SpriteMaterial,
  Texture,
  TorusGeometry,
  Vector2,
  Vector3,
} from 'three';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';
import { loft, panelUvs, seeded } from './geometry';

/** Draws hull plating: a colour map and a matching height map with seams, rivets and worn edges. */
function plating(size: number): { map: CanvasTexture; bump: CanvasTexture; rough: CanvasTexture } {
  const random = seeded(42);
  const make = () => {
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = size;
    return canvas.getContext('2d')!;
  };
  const [color, height, rough] = [make(), make(), make()];
  const u = size / 1024;
  const plate = (x: number, y: number, w: number, h: number, depth: number): void => {
    const splittable = Math.max(w, h) > 58 * u;
    if (depth > 0 && splittable && (random() < 0.8 || Math.max(w, h) > 300 * u)) {
      const t = 0.28 + random() * 0.44;
      if (w > h) {
        plate(x, y, w * t, h, depth - 1);
        plate(x + w * t, y, w * (1 - t), h, depth - 1);
      } else {
        plate(x, y, w, h * t, depth - 1);
        plate(x, y + h * t, w, h * (1 - t), depth - 1);
      }
      return;
    }
    const tone = 66 + random() * 22 + (random() < 0.07 ? 46 : 0) - (random() < 0.12 ? 34 : 0);
    color.fillStyle = `rgb(${tone * 0.97},${tone * 0.99},${tone * 1.05})`;
    color.fillRect(x, y, w, h);
    const lift = 158 + random() * 30;
    height.fillStyle = `rgb(${lift},${lift},${lift})`;
    height.fillRect(x, y, w, h);
    const shine = 105 + random() * 60;
    rough.fillStyle = `rgb(0,${shine},${200 + random() * 40})`;
    rough.fillRect(x, y, w, h);
    color.strokeStyle = 'rgba(10,12,18,.85)';
    color.lineWidth = 1.7 * u;
    color.strokeRect(x, y, w, h);
    color.strokeStyle = 'rgba(190,205,240,.1)';
    color.lineWidth = 1 * u;
    color.strokeRect(x + 3 * u, y + 3 * u, w - 6 * u, h - 6 * u);
    height.strokeStyle = '#111';
    height.lineWidth = 2.4 * u;
    height.strokeRect(x, y, w, h);
    if (random() < 0.4) {
      for (let i = 0; i < 4; i++) {
        const [rx, ry] = [x + (i % 2 ? w - 9 * u : 7 * u), y + (i > 1 ? h - 9 * u : 7 * u)];
        height.fillStyle = '#fff';
        height.fillRect(rx, ry, 3 * u, 3 * u);
        color.fillStyle = 'rgba(210,220,250,.35)';
        color.fillRect(rx, ry, 2 * u, 2 * u);
      }
    }
    if (random() < 0.15 && w > 34 * u && h > 34 * u) {
      const slats = 4 + Math.floor(random() * 5);
      for (let i = 0; i < slats; i++) {
        const sy = y + h * 0.2 + (i * h * 0.6) / slats;
        color.fillStyle = 'rgba(6,8,14,.85)';
        color.fillRect(x + w * 0.2, sy, w * 0.6, (h * 0.32) / slats);
        height.fillStyle = '#222';
        height.fillRect(x + w * 0.2, sy, w * 0.6, (h * 0.32) / slats);
      }
    }
  };
  plate(0, 0, size, size, 9);
  for (let i = 0; i < 900; i++) {
    const [x, y] = [random() * size, random() * size];
    color.strokeStyle = random() < 0.5 ? 'rgba(220,228,255,.07)' : 'rgba(0,0,8,.18)';
    color.lineWidth = random() * 2 * u;
    color.beginPath();
    color.moveTo(x, y);
    color.lineTo(x + (random() - 0.5) * 26 * u, y + random() * 70 * u);
    color.stroke();
  }
  const texture = (ctx: CanvasRenderingContext2D) => {
    const t = new CanvasTexture(ctx.canvas);
    t.wrapS = t.wrapT = RepeatWrapping;
    t.anisotropy = 4;
    return t;
  };
  const map = texture(color);
  map.colorSpace = SRGBColorSpace;
  return { map, bump: texture(height), rough: texture(rough) };
}

type Section = [z: number, width: number, height: number, y: number];

/** A chamfered eight-sided hull section: narrow on top, sharp at the waist. */
function hullRing([z, w, h, y]: Section, x = 0, top = 0.42): Vector3[] {
  return [
    [w * top, h],
    [w, h * 0.12],
    [w * 0.94, -h * 0.28],
    [w * 0.5, -h * 0.85],
    [-w * 0.5, -h * 0.85],
    [-w * 0.94, -h * 0.28],
    [-w, h * 0.12],
    [-w * top, h],
  ].map(([px, py]) => new Vector3(x + px, y + py, z));
}

type WingStation = { x: number; y: number; front: number; back: number; thick: number };

function wing(stations: WingStation[], side: number): BufferGeometry {
  const rings = stations.map(({ x, y, front, back, thick }) => {
    const at = (t: number, dy: number) => new Vector3(x * side, y + dy, front + (back - front) * t);
    const ring = [
      at(0, 0),
      at(0.28, thick),
      at(0.78, thick * 0.8),
      at(1, 0),
      at(0.78, -thick * 0.6),
      at(0.28, -thick * 0.7),
    ];
    return side > 0 ? ring.reverse() : ring;
  });
  return loft(rings);
}

function place(
  g: BufferGeometry,
  x: number,
  y: number,
  z: number,
  rx = 0,
  ry = 0,
  rz = 0,
): BufferGeometry {
  const m = new Matrix4().makeRotationX(rx);
  m.premultiply(new Matrix4().makeRotationY(ry)).premultiply(new Matrix4().makeRotationZ(rz));
  m.setPosition(x, y, z);
  return g.applyMatrix4(m);
}

const NACELLE = { x: 1.95, y: 0.02, end: 5.7 };

const flameVertex = /* glsl */ `
  varying vec2 vUv; varying vec3 vN; varying vec3 vV;
  void main() {
    vUv = uv;
    vec4 mv = modelViewMatrix * vec4(position, 1.0);
    vN = normalize(normalMatrix * normal);
    vV = normalize(-mv.xyz);
    gl_Position = projectionMatrix * mv;
  }`;

const flameFragment = /* glsl */ `
  uniform float uTime; uniform float uPower; uniform float uCore;
  varying vec2 vUv; varying vec3 vN; varying vec3 vV;
  float h(vec2 p) { return fract(sin(dot(p, vec2(41.3, 289.1))) * 43758.5); }
  float n(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h(i), h(i + vec2(1, 0)), f.x), mix(h(i + vec2(0, 1)), h(i + vec2(1, 1)), f.x), f.y);
  }
  void main() {
    float along = 1.0 - vUv.y;
    float body = pow(abs(dot(normalize(vN), normalize(vV))), mix(2.4, 1.3, uCore));
    float streak = 0.62 + 0.55 * n(vec2(vUv.x * 26.0, along * 5.0 - uTime * 7.0));
    float fade = pow(1.0 - along, mix(2.1, 3.2, uCore)) * smoothstep(0.0, 0.03, along + 0.02);
    vec3 outer = mix(vec3(0.16, 0.36, 1.0), vec3(0.42, 0.2, 0.95), along);
    vec3 color = mix(outer, vec3(0.8, 0.92, 1.0), uCore * (1.0 - along));
    float a = body * streak * fade * uPower;
    gl_FragColor = vec4(color * a * mix(1.15, 2.2, uCore), a);
  }`;

export interface Ship {
  group: Group;
  /** Sets engine power (0 idle, 1 full) and moves the flames on. */
  update(time: number, thrust: number): void;
}

/** Meteor's ship, built from code: no model file to download. */
export function buildShip(glow: Texture, textureSize: number): Ship {
  const group = new Group();
  const random = seeded(9);
  const plates = plating(textureSize);
  const hull = new MeshStandardMaterial({
    map: plates.map,
    bumpMap: plates.bump,
    bumpScale: 1.8,
    metalnessMap: plates.rough,
    roughnessMap: plates.rough,
    metalness: 0.85,
    roughness: 0.92,
    envMapIntensity: 1.05,
  });
  const dark = new MeshStandardMaterial({
    color: 0x141824,
    metalness: 0.9,
    roughness: 0.42,
    bumpMap: plates.bump,
    bumpScale: 1.6,
  });
  const glass = new MeshPhysicalMaterial({
    color: 0x0a1230,
    metalness: 0.2,
    roughness: 0.06,
    clearcoat: 1,
    envMapIntensity: 2.4,
  });
  const lamp = new MeshBasicMaterial({ color: new Color(0.75, 0.85, 1.9), toneMapped: false });
  const violet = new MeshBasicMaterial({ color: new Color(1.3, 0.7, 2.2), toneMapped: false });

  const plated: BufferGeometry[] = [];
  const shadowed: BufferGeometry[] = [];
  const lamps: BufferGeometry[] = [];
  const violets: BufferGeometry[] = [];
  const box = (w: number, h: number, d: number) => panelUvs(new BoxGeometry(w, h, d));

  // Fuselage, chin and spine.
  const body: Section[] = [
    [-7.9, 0.05, 0.04, -0.2],
    [-7.0, 0.34, 0.17, -0.14],
    [-5.2, 0.72, 0.42, -0.02],
    [-2.8, 1.02, 0.66, 0.05],
    [0, 1.3, 0.78, 0.08],
    [2.6, 1.5, 0.74, 0.1],
    [4.3, 1.3, 0.56, 0.1],
    [5.0, 0.9, 0.38, 0.1],
  ];
  plated.push(loft(body.map((s) => hullRing(s))));
  plated.push(
    loft(
      (
        [
          [-1.6, 0.16, 0.12, 0.8],
          [-0.6, 0.42, 0.3, 0.82],
          [2.4, 0.5, 0.34, 0.8],
          [4.7, 0.2, 0.16, 0.62],
        ] as Section[]
      ).map((s) => hullRing(s)),
    ),
  );
  shadowed.push(
    loft(
      (
        [
          [-5.4, 0.2, 0.1, -0.42],
          [-3.8, 0.46, 0.24, -0.6],
          [1.6, 0.8, 0.34, -0.68],
          [3.8, 0.4, 0.2, -0.5],
        ] as Section[]
      ).map((s) => hullRing(s)),
    ),
  );

  for (const side of [-1, 1]) {
    // Wings in three plates with gaps between them, so the silhouette reads as built, not moulded.
    plated.push(
      wing(
        [
          { x: 1.05, y: 0.1, front: -3.4, back: 4.2, thick: 0.24 },
          { x: 3.5, y: 0.0, front: 0.5, back: 4.6, thick: 0.17 },
        ],
        side,
      ),
    );
    plated.push(
      wing(
        [
          { x: 3.58, y: -0.01, front: 0.75, back: 4.75, thick: 0.15 },
          { x: 5.6, y: -0.24, front: 2.9, back: 5.4, thick: 0.1 },
        ],
        side,
      ),
    );
    plated.push(
      wing(
        [
          { x: 5.68, y: -0.25, front: 3.1, back: 5.6, thick: 0.09 },
          { x: 7.6, y: -0.72, front: 5.3, back: 6.5, thick: 0.02 },
        ],
        side,
      ),
    );
    // Canards.
    plated.push(
      wing(
        [
          { x: 0.6, y: 0.02, front: -5.6, back: -4.2, thick: 0.07 },
          { x: 2.0, y: -0.1, front: -4.3, back: -3.7, thick: 0.02 },
        ],
        side,
      ),
    );
    // Canted fins, lofted upwards.
    const fin = [
      { x: 1.55, y: 0.6, front: 2.0, back: 5.0, t: 0.1 },
      { x: 2.05, y: 1.5, front: 3.5, back: 5.5, t: 0.07 },
      { x: 2.45, y: 2.25, front: 4.8, back: 5.9, t: 0.02 },
    ].map((s) => {
      const ring = [
        [0, 0],
        [0.4, s.t],
        [1, 0],
        [0.4, -s.t],
      ].map(([k, dx]) => new Vector3((s.x + dx) * side, s.y, s.front + (s.back - s.front) * k));
      return side > 0 ? ring : ring.reverse();
    });
    plated.push(loft(fin));
    // Engine housing: intake, barrel and nozzle rings.
    const nx = NACELLE.x * side;
    plated.push(
      loft(
        (
          [
            [-1.5, 0.42, 0.34, 0.08],
            [0.3, 0.72, 0.62, 0.06],
            [2.6, 0.86, 0.8, 0.04],
            [3.2, 0.84, 0.8, 0.03],
          ] as Section[]
        ).map((s) => hullRing(s, nx, 0.6)),
      ),
    );
    shadowed.push(place(box(0.62, 0.34, 0.12), nx, 0.12, -1.52));
    const profile = [
      [0.74, 0],
      [0.92, 0.12],
      [0.92, 0.5],
      [0.82, 0.56],
      [0.82, 0.7],
      [0.95, 0.78],
      [0.97, 1.35],
      [0.86, 1.42],
      [0.86, 1.58],
      [0.93, 1.66],
      [0.88, 2.35],
      [0.8, 2.52],
      [0.7, 2.5],
      [0.72, 2.0],
      [0.42, 1.7],
      [0.0, 1.7],
    ];
    const barrel = new LatheGeometry(
      profile.map(([r, y]) => new Vector2(r, y)),
      40,
    );
    shadowed.push(place(panelUvs(barrel), nx, NACELLE.y, 3.18, Math.PI / 2));
    for (let i = 0; i < 18; i++) {
      const a = (i / 18) * Math.PI * 2;
      const petal = box(0.2, 0.07, 0.86);
      petal.applyMatrix4(new Matrix4().makeRotationX(-0.06).setPosition(0, 0.93, 0));
      petal.applyMatrix4(new Matrix4().makeRotationZ(a).setPosition(nx, NACELLE.y, 5.2));
      plated.push(petal);
    }
    for (const [r, z] of [
      [0.62, 5.0],
      [0.5, 4.96],
    ]) {
      lamps.push(place(new TorusGeometry(r, 0.028, 8, 40).toNonIndexed(), nx, NACELLE.y, z));
    }
    // Pipes along the housing, wing-tip rails and running lights.
    for (let i = 0; i < 4; i++) {
      const pipe = panelUvs(new CylinderGeometry(0.045, 0.045, 2.8, 8));
      shadowed.push(
        place(pipe, nx + (i - 1.5) * 0.17, 0.72 - Math.abs(i - 1.5) * 0.07, 1.9, Math.PI / 2),
      );
    }
    shadowed.push(
      place(
        panelUvs(new CylinderGeometry(0.075, 0.11, 2.9, 10)),
        5.64 * side,
        -0.24,
        3.7,
        Math.PI / 2,
      ),
    );
    lamps.push(
      place(
        new BoxGeometry(0.03, 0.04, 1.5).toNonIndexed(),
        1.02 * side,
        0.2,
        -1.7,
        0,
        -0.1 * side,
      ),
    );
    violets.push(place(new BoxGeometry(0.035, 0.035, 1.0).toNonIndexed(), 3.54 * side, 0.13, 2.9));
    lamps.push(place(new SphereGeometry(0.055, 8, 6).toNonIndexed(), 7.55 * side, -0.71, 5.9));
    violets.push(
      place(
        new BoxGeometry(0.03, 0.5, 0.05).toNonIndexed(),
        2.33 * side,
        1.95,
        5.72,
        0,
        0,
        -0.5 * side,
      ),
    );
  }

  // Surface clutter where a real hull has it: along the spine and over the engines.
  for (let i = 0; i < 230; i++) {
    const [w, h, d] = [0.05 + random() * 0.24, 0.03 + random() * 0.1, 0.06 + random() * 0.42];
    const over = i % 3;
    const x =
      over === 0
        ? (random() - 0.5) * 0.95
        : (over === 1 ? 1 : -1) * (NACELLE.x + (random() - 0.5) * 0.85);
    const z = over === 0 ? -0.9 + random() * 5.2 : 0.4 + random() * 2.7;
    const y =
      over === 0
        ? 0.86 + (z > 0 && z < 3 ? 0.27 : 0.1) * (Math.abs(x) < 0.24 ? 1 : 0.1)
        : 0.62 + (z - 0.4) * 0.07;
    (random() < 0.5 ? plated : shadowed).push(place(box(w, h, d), x, y, z));
  }
  for (let i = 0; i < 26; i++) {
    lamps.push(
      place(
        new BoxGeometry(0.025, 0.02, 0.05).toNonIndexed(),
        (random() - 0.5) * 1.7,
        0.72 - random() * 0.4,
        -3 + random() * 7,
      ),
    );
  }

  const add = (parts: BufferGeometry[], material: MeshStandardMaterial | MeshBasicMaterial) => {
    parts.forEach((p) => p.deleteAttribute('uv1'));
    const mesh = new Mesh(mergeGeometries(parts), material);
    parts.forEach((p) => p.dispose());
    group.add(mesh);
  };
  add(plated, hull);
  add(shadowed, dark);
  add(lamps, lamp);
  add(violets, violet);

  const canopy = new Mesh(new SphereGeometry(1, 32, 18), glass);
  canopy.scale.set(0.46, 0.44, 1.65);
  canopy.position.set(0, 0.52, -3.0);
  canopy.rotation.x = 0.1;
  group.add(canopy);
  const frames = [-3.9, -3.1, -2.2].map((z) => {
    const r = Math.sqrt(Math.max(0, 1 - ((z + 3) / 1.65) ** 2));
    return place(panelUvs(new TorusGeometry(0.47 * r, 0.026, 6, 28)), 0, 0.52 - (z + 3) * 0.1, z);
  });
  add(frames, dark);

  // Engines: a hot disc, two nested flames and a soft glow each, plus one light that spills on the hull.
  const flames: ShaderMaterial[] = [];
  const glows: Sprite[] = [];
  const cones: Mesh[] = [];
  for (const side of [-1, 1]) {
    for (const core of [0, 1]) {
      const material = new ShaderMaterial({
        uniforms: { uTime: { value: 0 }, uPower: { value: 1 }, uCore: { value: core } },
        vertexShader: flameVertex,
        fragmentShader: flameFragment,
        transparent: true,
        depthWrite: false,
        blending: AdditiveBlending,
        side: DoubleSide,
      });
      const length = core ? 11 : 22;
      const geometry = new CylinderGeometry(
        core ? 0.5 : 0.72,
        core ? 0.1 : 0.62,
        length,
        36,
        1,
        true,
      );
      geometry.translate(0, -length / 2, 0).rotateX(-Math.PI / 2);
      const cone = new Mesh(geometry, material);
      cone.position.set(NACELLE.x * side, NACELLE.y, 5.2);
      flames.push(material);
      cones.push(cone);
      group.add(cone);
    }
    for (const [scale, z, opacity] of [
      [4.6, 5.9, 0.95],
      [11, 6.8, 0.36],
    ]) {
      const sprite = new Sprite(
        new SpriteMaterial({
          map: glow,
          color: 0x6f9dff,
          blending: AdditiveBlending,
          depthWrite: false,
          transparent: true,
          opacity,
        }),
      );
      sprite.scale.setScalar(scale);
      sprite.position.set(NACELLE.x * side, NACELLE.y, z);
      sprite.userData = { scale, opacity };
      glows.push(sprite);
      group.add(sprite);
    }
  }
  const spill = new PointLight(0x5b8bff, 60, 16, 1.7);
  spill.position.set(0, 1.4, 7);
  group.add(spill);

  return {
    group,
    update(time, thrust) {
      const flicker = 1 + Math.sin(time * 31) * 0.025 + Math.sin(time * 47) * 0.02;
      const power = (0.35 + thrust * 0.75) * flicker;
      flames.forEach((m) => {
        m.uniforms['uTime'].value = time;
        m.uniforms['uPower'].value = power;
      });
      cones.forEach((c) => c.scale.set(1, 1, 0.45 + thrust * 0.6));
      glows.forEach((g) => {
        g.scale.setScalar(g.userData['scale'] * (0.7 + 0.35 * power));
        (g.material as SpriteMaterial).opacity = g.userData['opacity'] * Math.min(1, power);
      });
      spill.intensity = 60 * power;
    },
  };
}
