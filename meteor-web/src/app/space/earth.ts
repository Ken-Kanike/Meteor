import {
  AdditiveBlending,
  BackSide,
  Color,
  Group,
  Mesh,
  ShaderMaterial,
  SphereGeometry,
  Texture,
  Vector3,
} from 'three';

const vertex = /* glsl */ `
  varying vec2 vUv; varying vec3 vN; varying vec3 vP;
  void main() {
    vUv = uv;
    vN = normalize(mat3(modelMatrix) * normal);
    vec4 w = modelMatrix * vec4(position, 1.0);
    vP = w.xyz;
    gl_Position = projectionMatrix * viewMatrix * w;
  }`;

const surface = /* glsl */ `
  uniform sampler2D uDay, uNight, uClouds; uniform vec3 uSun; uniform float uDrift;
  varying vec2 vUv; varying vec3 vN; varying vec3 vP;
  void main() {
    vec3 n = normalize(vN), v = normalize(cameraPosition - vP);
    float sun = dot(n, uSun);
    float day = smoothstep(-0.06, 0.55, sun);
    float dusk = smoothstep(-0.2, 0.02, sun) * (1.0 - smoothstep(0.02, 0.32, sun));
    vec3 ground = pow(texture2D(uDay, vUv).rgb, vec3(1.15));
    float cloud = texture2D(uClouds, vec2(vUv.x + uDrift, vUv.y)).r;
    float shade = texture2D(uClouds, vec2(vUv.x + uDrift + 0.0025, vUv.y - 0.0015)).r;
    float sea = smoothstep(0.02, 0.12, ground.b - ground.r);
    float glint = pow(max(dot(reflect(-uSun, n), v), 0.0), 22.0) * sea * (1.0 - cloud);
    vec3 lit = mix(ground * vec3(0.85, 0.95, 1.2) * (1.0 - shade * 0.45), vec3(0.93, 0.96, 1.05), cloud * 0.9);
    vec3 color = lit * (day * 1.25) + vec3(1.0, 0.93, 0.8) * glint * day * 0.9;
    color += vec3(0.95, 0.42, 0.24) * dusk * 0.045 * (0.3 + cloud);
    vec3 lights = texture2D(uNight, vUv).rgb;
    float city = pow(smoothstep(0.035, 0.42, lights.r + (lights.r - lights.b) * 0.9), 1.25);
    color += vec3(1.0, 0.6, 0.27) * city * (1.0 - day) * (1.0 - cloud * 0.6) * 2.6;
    color += (vec3(0.0016, 0.004, 0.014) + ground * 0.02 + cloud * vec3(0.005, 0.009, 0.02)) * (1.0 - day);
    float rim = pow(1.0 - max(dot(n, v), 0.0), 3.2);
    color += vec3(0.24, 0.5, 1.0) * rim * (0.035 + smoothstep(-0.3, 0.6, sun) * 1.35);
    gl_FragColor = vec4(color, 1.0);
    #include <tonemapping_fragment>
    #include <colorspace_fragment>
  }`;

const air = /* glsl */ `
  uniform vec3 uSun; uniform vec3 uColor;
  varying vec3 vN; varying vec3 vP;
  void main() {
    vec3 n = normalize(vN), v = normalize(cameraPosition - vP);
    float edge = clamp(dot(-n, v), 0.0, 1.0);
    float glow = pow(smoothstep(0.0, 0.42, edge), 2.6);
    float sun = smoothstep(-0.4, 0.8, dot(n, uSun));
    gl_FragColor = vec4(uColor * glow * (0.012 + sun * 1.5), glow);
  }`;

export interface Earth {
  group: Group;
  update(time: number): void;
}

/** Earth of radius 1, lit by one sun: day side, city lights at night, drifting clouds and a thin blue atmosphere. */
export function buildEarth(
  textures: { day: Texture; night: Texture; clouds: Texture },
  sun: Vector3,
  segments: number,
): Earth {
  const group = new Group();
  const uniforms = {
    uDay: { value: textures.day },
    uNight: { value: textures.night },
    uClouds: { value: textures.clouds },
    uSun: { value: sun },
    uDrift: { value: 0 },
  };
  const globe = new Mesh(
    new SphereGeometry(1, segments, segments / 2),
    new ShaderMaterial({ uniforms, vertexShader: vertex, fragmentShader: surface }),
  );
  const tilt = new Group();
  tilt.rotation.set(1.18, 0, -0.18);
  tilt.add(globe);
  const halo = new Mesh(
    new SphereGeometry(1.085, segments, segments / 2),
    new ShaderMaterial({
      uniforms: { uSun: { value: sun }, uColor: { value: new Color(0.22, 0.48, 1) } },
      vertexShader: vertex,
      fragmentShader: air,
      side: BackSide,
      transparent: true,
      depthWrite: false,
      blending: AdditiveBlending,
    }),
  );
  group.add(tilt, halo);
  return {
    group,
    update(time) {
      globe.rotation.y = 2.44 + time * 0.018;
      uniforms.uDrift.value = time * 0.0009;
    },
  };
}
