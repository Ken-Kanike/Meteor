import {
  ACESFilmicToneMapping,
  AdditiveBlending,
  BackSide,
  BufferAttribute,
  BufferGeometry,
  CanvasTexture,
  Color,
  DirectionalLight,
  Euler,
  Group,
  HemisphereLight,
  InstancedMesh,
  LoadingManager,
  Matrix4,
  Mesh,
  MeshBasicMaterial,
  MeshStandardMaterial,
  PMREMGenerator,
  PerspectiveCamera,
  Points,
  Quaternion,
  SRGBColorSpace,
  Scene,
  ShaderMaterial,
  SphereGeometry,
  Sprite,
  SpriteMaterial,
  Texture,
  TextureLoader,
  Vector3,
  WebGLRenderer,
} from 'three';
import { Earth, buildEarth } from './earth';
import { rock, seeded } from './geometry';
import { Ship, buildShip } from './ship';
import { Shot, SHOTS, blend, portrait } from './shots';

export interface EngineOptions {
  /** Phones and small laptops get lighter textures, fewer rocks and a lower pixel ratio. */
  lite: boolean;
  /** Draw single frames only, for people who asked their system for less motion. */
  still: boolean;
}

const SUN = new Vector3(0.78, -0.3, -0.5).normalize();

function radial(size: number, stops: [number, string][]): CanvasTexture {
  const canvas = document.createElement('canvas');
  canvas.width = canvas.height = size;
  const ctx = canvas.getContext('2d')!;
  const g = ctx.createRadialGradient(size / 2, size / 2, 0, size / 2, size / 2, size / 2);
  stops.forEach(([at, color]) => g.addColorStop(at, color));
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, size, size);
  return new CanvasTexture(canvas);
}

interface Drifter {
  mesh: InstancedMesh;
  index: number;
  at: Vector3;
  speed: number;
  spin: Euler;
  rate: Vector3;
  scale: number;
}

interface Streak {
  line: Mesh;
  from: Vector3;
  velocity: Vector3;
  born: number;
  life: number;
}

/** The scene behind Meteor: Earth, a ship, drifting rocks and the odd meteor. It sits behind the public pages. */
export class SpaceEngine {
  private readonly renderer: WebGLRenderer;
  private readonly scene = new Scene();
  private readonly camera = new PerspectiveCamera(35, 1, 0.5, 900);
  private readonly rig = new Group();
  private earth!: Earth;
  private ship!: Ship;
  private readonly drifters: Drifter[] = [];
  private readonly streaks: Streak[] = [];
  private flare!: Sprite;
  private flareWide!: Sprite;
  private stars!: Points;
  private key!: DirectionalLight;

  private goal: Shot = SHOTS.hero;
  private now: Shot = SHOTS.hero;
  private readonly pointer = { x: 0, y: 0, sx: 0, sy: 0 };
  private frame = 0;
  private clock = 0;
  private last = 0;
  private ratio: number;
  private slow = 0;
  private samples = 0;
  private readonly interval = 1000 / 60 - 2;
  private nextStreak = 2.5;

  constructor(
    private readonly canvas: HTMLCanvasElement,
    private readonly options: EngineOptions,
  ) {
    this.renderer = new WebGLRenderer({
      canvas,
      antialias: !options.lite,
      powerPreference: 'high-performance',
      stencil: false,
    });
    this.renderer.toneMapping = ACESFilmicToneMapping;
    this.renderer.toneMappingExposure = 1.05;
    this.renderer.setClearColor(0x02040b, 1);
    this.ratio = Math.min(window.devicePixelRatio || 1, options.lite ? 1.25 : 1.75);
  }

  /** Downloads the textures, builds the scene and compiles its shaders without blocking the page. */
  async load(progress: (done: number) => void): Promise<void> {
    const size = this.options.lite ? 1024 : 2048;
    const manager = new LoadingManager();
    let share = 0;
    manager.onProgress = (_url, loaded, total) => progress((share = (loaded / total) * 0.6));
    const loader = new TextureLoader(manager);
    const [day, night, clouds] = await Promise.all([
      loader.loadAsync(`space/earth-day-${size}.webp`),
      loader.loadAsync(`space/earth-night-${size}.webp`),
      loader.loadAsync('space/clouds.webp'),
    ]);
    [day, night, clouds].forEach((t) => {
      t.wrapS = 1000;
      t.anisotropy = 4;
    });
    day.colorSpace = SRGBColorSpace;

    // Each part is built in its own task, so scrolling and typing stay smooth meanwhile.
    const steps: (() => void)[] = [
      () => this.lights(),
      () => this.sky(),
      () => {
        this.earth = buildEarth({ day, night, clouds }, SUN, this.options.lite ? 72 : 128);
        this.scene.add(this.earth.group);
      },
      () => {
        const glow = radial(128, [
          [0, 'rgba(255,255,255,1)'],
          [0.14, 'rgba(205,225,255,.8)'],
          [0.4, 'rgba(110,150,255,.2)'],
          [1, 'rgba(60,80,255,0)'],
        ]);
        this.ship = buildShip(glow, this.options.lite ? 512 : 1024);
        this.rig.add(this.ship.group);
        this.scene.add(this.rig);
      },
      () => this.rocks(),
      () => this.sun(),
      () => this.meteors(),
    ];
    for (const [i, step] of steps.entries()) {
      step();
      progress(share + ((i + 1) / steps.length) * 0.3);
      await new Promise((r) => setTimeout(r));
    }
    this.scene.add(this.camera);
    this.resize();
    this.pose(0);
    await this.renderer.compileAsync(this.scene, this.camera);
    this.draw(0);
    progress(1);
  }

  /** Moves to a framing; the camera eases there over about a second. */
  aim(shot: Shot, now = false): void {
    this.goal = shot;
    if (now || this.options.still) {
      this.now = shot;
    }
    if (this.options.still && this.ship) {
      this.draw(0);
    }
  }

  point(x: number, y: number): void {
    this.pointer.x = x;
    this.pointer.y = y;
  }

  /** Runs the animation, at most 60 frames a second. */
  start(): void {
    if (this.frame || this.options.still) {
      return;
    }
    this.last = performance.now();
    const loop = (t: number) => {
      this.frame = requestAnimationFrame(loop);
      const elapsed = t - this.last;
      if (elapsed < this.interval) {
        return;
      }
      this.last = t;
      this.adapt(elapsed);
      this.draw(Math.min(elapsed / 1000, 0.05));
    };
    this.frame = requestAnimationFrame(loop);
  }

  stop(): void {
    cancelAnimationFrame(this.frame);
    this.frame = 0;
  }

  resize(): void {
    const { clientWidth: w, clientHeight: h } = this.canvas;
    if (!w || !h) {
      return;
    }
    this.renderer.setPixelRatio(this.ratio);
    this.renderer.setSize(w, h, false);
    this.camera.aspect = w / h;
    this.camera.updateProjectionMatrix();
    if (!this.frame && this.ship) {
      this.draw(0);
    }
  }

  dispose(): void {
    this.stop();
    this.scene.traverse((o) => {
      const mesh = o as Mesh;
      mesh.geometry?.dispose();
      const materials = mesh.material ? [mesh.material].flat() : [];
      for (const m of materials) {
        Object.values(m).forEach((v) => v instanceof Texture && v.dispose());
        m.dispose();
      }
    });
    this.scene.environment?.dispose();
    this.renderer.dispose();
  }

  /** Lowers the resolution when frames keep arriving late, so slow machines stay smooth. */
  private adapt(elapsed: number): void {
    this.samples++;
    if (elapsed > Math.max(this.interval * 1.7, 27)) {
      this.slow++;
    }
    if (this.samples >= 60) {
      if (this.slow > 24 && this.ratio > 0.7) {
        this.ratio = Math.max(0.7, this.ratio * 0.8);
        this.resize();
      }
      this.samples = this.slow = 0;
    }
  }

  private lights(): void {
    // A tiny studio, blurred into reflections: cool light from the planet, violet from below.
    const studio = new Scene();
    const panel = (color: number, power: number, x: number, y: number, z: number, s: number) => {
      const m = new Mesh(
        new SphereGeometry(s, 16, 12),
        new MeshBasicMaterial({ color: new Color(color).multiplyScalar(power) }),
      );
      m.position.set(x, y, z);
      studio.add(m);
    };
    studio.add(
      new Mesh(
        new SphereGeometry(50, 16, 12),
        new MeshBasicMaterial({ color: 0x070b18, side: BackSide }),
      ),
    );
    panel(0x86b4ff, 7, -14, 22, -10, 9);
    panel(0xdfeaff, 24, 26, 6, -16, 4);
    panel(0x7a4dff, 5, 4, -24, 8, 8);
    panel(0x4a76ff, 3, -28, 0, 12, 7);
    const pmrem = new PMREMGenerator(this.renderer);
    this.scene.environment = pmrem.fromScene(studio, 0.03).texture;
    pmrem.dispose();
    this.key = new DirectionalLight(0xe6edff, 5.4);
    this.key.position.set(30, 22, -22);
    const fill = new DirectionalLight(0x7f9fe6, 1.0);
    fill.position.set(-26, 26, 14);
    const front = new DirectionalLight(0xa9c0ff, 0.9);
    front.position.set(-4, 8, 30);
    const under = new DirectionalLight(0x7f6bd8, 0.5);
    under.position.set(6, -20, 10);
    this.scene.add(this.key, fill, front, under, new HemisphereLight(0x2b3a5e, 0x07060c, 0.45));
  }

  private sky(): void {
    const random = seeded(3);
    const count = this.options.lite ? 900 : 2200;
    const at = new Float32Array(count * 3);
    const look = new Float32Array(count * 3);
    for (let i = 0; i < count; i++) {
      at.set([(random() - 0.5) * 760, (random() - 0.5) * 460, -420 - random() * 120], i * 3);
      look.set([0.7 + Math.pow(random(), 7) * 3.4, random() * 6.28, random()], i * 3);
    }
    const g = new BufferGeometry();
    g.setAttribute('position', new BufferAttribute(at, 3));
    g.setAttribute('look', new BufferAttribute(look, 3));
    this.stars = new Points(
      g,
      new ShaderMaterial({
        uniforms: { uTime: { value: 0 }, uRatio: { value: this.ratio } },
        vertexShader: /* glsl */ `
          attribute vec3 look; uniform float uTime, uRatio; varying float vA; varying float vT;
          void main() {
            vA = 0.32 + 0.4 * look.z + 0.2 * sin(uTime * (0.4 + look.z) + look.y); vT = look.z;
            gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
            gl_PointSize = look.x * 1.7 * uRatio;
          }`,
        fragmentShader: /* glsl */ `
          varying float vA; varying float vT;
          void main() {
            float d = length(gl_PointCoord - 0.5);
            gl_FragColor = vec4(mix(vec3(0.7, 0.8, 1.0), vec3(1.0, 0.92, 0.86), step(0.82, vT)), vA * smoothstep(0.5, 0.05, d));
          }`,
        transparent: true,
        depthWrite: false,
        blending: AdditiveBlending,
      }),
    );
    this.scene.add(this.stars);
    const haze = (color: string, x: number, y: number, s: number, opacity: number) => {
      const map = radial(128, [
        [0, color],
        [0.5, color.replace(',1)', ',.3)')],
        [1, color.replace(',1)', ',0)')],
      ]);
      const sprite = new Sprite(
        new SpriteMaterial({
          map,
          transparent: true,
          opacity,
          depthWrite: false,
          blending: AdditiveBlending,
        }),
      );
      sprite.position.set(x, y, -410);
      sprite.scale.set(s * 1.7, s, 1);
      this.scene.add(sprite);
    };
    haze('rgba(24,46,150,1)', 120, -30, 300, 0.2);
    haze('rgba(66,30,150,1)', 30, -130, 260, 0.13);
  }

  private rocks(): void {
    const random = seeded(21);
    const material = new MeshStandardMaterial({
      color: 0x3b3835,
      roughness: 0.98,
      metalness: 0,
      envMapIntensity: 0.16,
    });
    const lite = this.options.lite;
    const place = (
      detail: number,
      seeds: number[],
      each: number,
      spawn: () => { at: Vector3; scale: number },
    ) => {
      for (const seed of seeds) {
        const mesh = new InstancedMesh(rock(detail, seed), material, each);
        mesh.frustumCulled = false;
        this.scene.add(mesh);
        for (let index = 0; index < each; index++) {
          this.drifters.push({
            mesh,
            index,
            ...spawn(),
            speed: 0.12 + random() * 0.3,
            spin: new Euler(random() * 6, random() * 6, random() * 6),
            rate: new Vector3(
              (random() - 0.5) * 0.12,
              (random() - 0.5) * 0.16,
              (random() - 0.5) * 0.1,
            ),
          });
        }
      }
    };
    // A far belt sweeping from lower left to right, then a few large ones near the ship.
    place(lite ? 4 : 6, [1.3, 4.1, 8.7], lite ? 26 : 60, () => {
      const t = random();
      return {
        at: new Vector3(
          -34 + t * 104,
          -23 + Math.pow(t, 1.8) * 19 + (random() - 0.5) * 15,
          -72 - random() * 46,
        ),
        scale: 0.1 + Math.pow(random(), 5) * 1.5,
      };
    });
    const near: [number, number, number, number][] = [
      [18.5, 3.9, -52, 2.0],
      [23.5, 3.2, -50, 2.7],
      [-1.4, 0.2, -56, 1.35],
      [4.6, 3.6, -60, 0.6],
      [10.6, 3.9, -62, 0.55],
      [21, -6.4, -56, 1.2],
      [17.2, -8.7, -48, 0.9],
      [-3.6, -11.6, -52, 1.1],
      [6.4, 6.2, -66, 0.4],
      [-20, -13.6, -58, 1.7],
    ];
    let i = 0;
    place(lite ? 12 : 26, [2.2, 6.4], near.length / 2, () => {
      const [x, y, z, scale] = near[i++];
      return { at: new Vector3(x, y, z), scale };
    });
  }

  private sun(): void {
    const core = radial(256, [
      [0, 'rgba(255,255,255,1)'],
      [0.05, 'rgba(255,250,240,1)'],
      [0.13, 'rgba(255,205,170,.5)'],
      [0.36, 'rgba(110,130,255,.15)'],
      [1, 'rgba(60,60,255,0)'],
    ]);
    const additive = {
      transparent: true,
      depthWrite: false,
      depthTest: false,
      blending: AdditiveBlending,
    };
    this.flare = new Sprite(new SpriteMaterial({ map: core, ...additive }));
    const canvas = document.createElement('canvas');
    canvas.width = 512;
    canvas.height = 32;
    const ctx = canvas.getContext('2d')!;
    const wide = ctx.createLinearGradient(0, 0, 512, 0);
    wide.addColorStop(0, 'rgba(80,120,255,0)');
    wide.addColorStop(0.5, 'rgba(200,220,255,.9)');
    wide.addColorStop(1, 'rgba(80,120,255,0)');
    ctx.fillStyle = wide;
    for (let y = 0; y < 32; y++) {
      ctx.globalAlpha = Math.pow(1 - Math.abs(y - 15.5) / 16, 7);
      ctx.fillRect(0, y, 512, 1);
    }
    this.flareWide = new Sprite(
      new SpriteMaterial({ map: new CanvasTexture(canvas), ...additive }),
    );
    this.scene.add(this.flare, this.flareWide);
  }

  private meteors(): void {
    const material = () =>
      new ShaderMaterial({
        uniforms: { uFade: { value: 0 } },
        vertexShader:
          'varying vec2 vUv; void main() { vUv = uv; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }',
        fragmentShader: /* glsl */ `
          uniform float uFade; varying vec2 vUv;
          void main() {
            float across = 1.0 - abs(vUv.y - 0.5) * 2.0;
            float a = pow(vUv.x, 3.0) * pow(across, 1.5) * uFade;
            gl_FragColor = vec4(mix(vec3(0.45, 0.35, 1.0), vec3(0.9, 0.97, 1.0), vUv.x) * a * 1.6, a);
          }`,
        transparent: true,
        depthWrite: false,
        blending: AdditiveBlending,
      });
    for (let i = 0; i < 3; i++) {
      const g = new BufferGeometry();
      g.setAttribute(
        'position',
        new BufferAttribute(
          new Float32Array([
            -1, -0.5, 0, 0, -0.5, 0, 0, 0.5, 0, -1, -0.5, 0, 0, 0.5, 0, -1, 0.5, 0,
          ]),
          3,
        ),
      );
      g.setAttribute(
        'uv',
        new BufferAttribute(new Float32Array([0, 0, 1, 0, 1, 1, 0, 0, 1, 1, 0, 1]), 2),
      );
      const line = new Mesh(g, material());
      line.visible = false;
      line.frustumCulled = false;
      this.scene.add(line);
      this.streaks.push({ line, from: new Vector3(), velocity: new Vector3(), born: -9, life: 1 });
    }
  }

  private draw(delta: number): void {
    this.clock += delta;
    if (delta) {
      const ease = 1 - Math.exp(-delta * 2.6);
      this.now = blend(this.now, this.goal, ease);
      this.pointer.sx += (this.pointer.x - this.pointer.sx) * ease;
      this.pointer.sy += (this.pointer.y - this.pointer.sy) * ease;
    }
    this.pose(delta);
    this.renderer.render(this.scene, this.camera);
  }

  private pose(delta: number): void {
    const t = this.clock;
    const { sx, sy } = this.pointer;
    const shot = portrait(this.now, this.camera.aspect);
    const [ex, ey, ez, er] = shot.earth;
    this.camera.position.set(sx * 1.3, -sy * 0.8, 0);
    this.camera.rotation.set(sy * 0.006, -sx * 0.009, 0);

    this.earth.group.position.set(ex, ey, ez);
    this.earth.group.scale.setScalar(er);
    this.earth.update(t + 40);

    this.rig.position.set(
      shot.ship[0] + Math.sin(t * 0.37) * 0.26,
      shot.ship[1] + Math.sin(t * 0.61) * 0.3,
      shot.ship[2],
    );
    this.rig.rotation.set(
      shot.turn[0] + Math.sin(t * 0.5) * 0.022 - sy * 0.05,
      shot.turn[1] - sx * 0.07,
      shot.turn[2] + Math.sin(t * 0.43) * 0.045 - sx * 0.08,
      'YXZ',
    );
    this.ship.update(t, 1);

    // The sun sits where its light grazes the planet's edge, seen from the camera.
    const toSun = SUN.clone().setZ(0).normalize();
    this.flare.position.set(ex + toSun.x * er * 0.985, ey + toSun.y * er * 0.985, ez + 4);
    this.flareWide.position.copy(this.flare.position);
    const pulse = 1 + Math.sin(t * 0.9) * 0.03;
    this.flare.scale.setScalar(er * 0.95 * pulse);
    this.flareWide.scale.set(er * 1.5 * pulse, er * 0.035, 1);

    (this.stars.material as ShaderMaterial).uniforms['uTime'].value = t;
    const m = new Matrix4();
    const q = new Quaternion();
    const s = new Vector3();
    const p = new Vector3();
    for (const d of this.drifters) {
      d.spin.x += d.rate.x * delta;
      d.spin.y += d.rate.y * delta;
      d.spin.z += d.rate.z * delta;
      d.at.x -= d.speed * delta * 0.9;
      if (d.at.x < -48) d.at.x += 118;
      p.copy(d.at);
      p.y += Math.sin(t * 0.35 + d.index * 1.7) * 0.22;
      m.compose(p, q.setFromEuler(d.spin), s.setScalar(d.scale));
      d.mesh.setMatrixAt(d.index, m);
      d.mesh.instanceMatrix.needsUpdate = true;
    }
    this.shoot(t);
  }

  /** Sends a meteor across the sky every few seconds. */
  private shoot(t: number): void {
    if (t > this.nextStreak) {
      const idle = this.streaks.find((s) => t - s.born > s.life);
      if (idle) {
        const a = -2.55 + Math.random() * 0.35;
        idle.from.set(10 + Math.random() * 130, 55 + Math.random() * 45, -260);
        idle.velocity.set(Math.cos(a), Math.sin(a), 0).multiplyScalar(110 + Math.random() * 70);
        idle.born = t;
        idle.life = 0.9 + Math.random() * 0.7;
        idle.line.rotation.z = a;
        idle.line.scale.set(26 + Math.random() * 26, 0.55, 1);
      }
      this.nextStreak = t + 5 + Math.random() * 7;
    }
    for (const s of this.streaks) {
      const age = (t - s.born) / s.life;
      s.line.visible = age >= 0 && age < 1;
      if (s.line.visible) {
        s.line.position.copy(s.from).addScaledVector(s.velocity, age * s.life);
        (s.line.material as ShaderMaterial).uniforms['uFade'].value = Math.sin(age * Math.PI);
      }
    }
  }
}
