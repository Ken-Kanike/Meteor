import {
  Component,
  DestroyRef,
  ElementRef,
  afterNextRender,
  effect,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import type { SpaceEngine } from './engine';
import { SHOTS } from './shots';
import { SpaceService } from './space.service';

/**
 * The background of the public pages. A still picture of the scene shows at once; Three.js, the textures and the ship load after the
 * page is idle and fade in over it. Browsers without WebGL, and people on data saver, keep the still.
 */
@Component({
  selector: 'app-space-stage',
  template: `
    <picture class="still" [class.gone]="live()">
      <source media="(max-aspect-ratio: 4/5)" srcset="space/still-tall.webp" />
      <img src="space/still-wide.webp" alt="" fetchpriority="high" />
    </picture>
    <canvas #canvas [class.live]="live()"></canvas>
    <div class="shade"></div>
  `,
  host: { 'aria-hidden': 'true' },
  styles: `
    :host {
      position: fixed;
      inset: 0;
      z-index: -1;
      background: #02040b;
      overflow: hidden;
    }
    canvas,
    .still,
    .still img,
    .shade {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
    }
    .still img {
      object-fit: cover;
      object-position: 60% 50%;
    }
    /* The wide still is 12:5, wider than most windows, and shares the scene's camera. Filling the height and cropping
       both sides equally puts every part where the 3D scene will draw it. */
    @media (min-aspect-ratio: 5/4) {
      .still img {
        object-position: 50% 50%;
      }
    }
    .still {
      transition:
        opacity 1.1s ease 0.2s,
        visibility 0s 1.4s;
    }
    .still.gone {
      opacity: 0;
      visibility: hidden;
    }
    canvas {
      opacity: 0;
      transition: opacity 0.9s ease;
    }
    canvas.live {
      opacity: 1;
    }
    /* Keeps the headline readable while the planet turns behind it. */
    .shade {
      background: linear-gradient(
        90deg,
        rgb(2 4 11 / 0.72),
        rgb(2 4 11 / 0.3) 34%,
        transparent 58%
      );
    }
    @media (max-width: 820px) {
      .shade {
        background: linear-gradient(
          180deg,
          rgb(2 4 11 / 0.72),
          rgb(2 4 11 / 0.5) 38%,
          transparent 62%
        );
      }
    }
  `,
})
export class SpaceStage {
  protected readonly space = inject(SpaceService);
  protected readonly live = signal(false);
  private readonly canvas = viewChild.required<ElementRef<HTMLCanvasElement>>('canvas');
  private readonly destroyRef = inject(DestroyRef);
  private engine: SpaceEngine | null = null;
  private gone = false;

  constructor() {
    afterNextRender(() => this.whenIdle(() => void this.load()));
    effect(() => this.engine?.aim(SHOTS[this.space.shot()]));
    effect(() => {
      this.space.inView();
      this.run();
    });
    this.destroyRef.onDestroy(() => {
      this.gone = true;
      this.engine?.dispose();
    });
  }

  private whenIdle(start: () => void): void {
    const go = () =>
      'requestIdleCallback' in window
        ? requestIdleCallback(start, { timeout: 1500 })
        : setTimeout(start, 300);
    if (document.readyState === 'complete') {
      go();
    } else {
      window.addEventListener('load', go, { once: true });
    }
  }

  private async load(): Promise<void> {
    const device = navigator as Navigator & {
      deviceMemory?: number;
      connection?: { saveData?: boolean };
    };
    if (this.gone) {
      return;
    }
    if (device.connection?.saveData || !this.supported()) {
      this.space.progress.set(1);
      return;
    }
    try {
      this.space.progress.set(0.06);
      const { SpaceEngine } = await import('./engine');
      const still = matchMedia('(prefers-reduced-motion: reduce)').matches;
      const lite =
        matchMedia('(max-width: 820px), (pointer: coarse)').matches ||
        (device.deviceMemory ?? 8) < 4 ||
        (navigator.hardwareConcurrency ?? 8) < 4;
      const engine = new SpaceEngine(this.canvas().nativeElement, { lite, still });
      engine.aim(SHOTS[this.space.shot()], true);
      await engine.load((done) => this.space.progress.set(done));
      if (this.gone) {
        engine.dispose();
        return;
      }
      this.engine = engine;
      engine.aim(SHOTS[this.space.shot()], true);
      this.listen(engine);
      this.live.set(true);
      this.run();
    } catch (e) {
      // The still picture is already showing, so the page loses only the motion.
      console.warn('The 3D background could not start', e);
      this.space.progress.set(1);
    }
  }

  private supported(): boolean {
    try {
      return !!document.createElement('canvas').getContext('webgl2');
    } catch {
      return false;
    }
  }

  private listen(engine: SpaceEngine): void {
    const move = (e: PointerEvent) => {
      if (e.pointerType === 'mouse') {
        engine.point((e.clientX / innerWidth) * 2 - 1, (e.clientY / innerHeight) * 2 - 1);
      }
    };
    const resize = () => engine.resize();
    const visibility = () => this.run();
    addEventListener('pointermove', move, { passive: true });
    addEventListener('resize', resize, { passive: true });
    document.addEventListener('visibilitychange', visibility);
    const canvas = this.canvas().nativeElement;
    canvas.addEventListener('webglcontextlost', (e) => {
      e.preventDefault();
      engine.stop();
      this.live.set(false);
    });
    this.destroyRef.onDestroy(() => {
      removeEventListener('pointermove', move);
      removeEventListener('resize', resize);
      document.removeEventListener('visibilitychange', visibility);
    });
  }

  /** Animates only while someone can see it. */
  private run(): void {
    const engine = this.engine;
    if (!engine) {
      return;
    }
    if (document.hidden || !this.space.inView() || !this.live()) {
      engine.stop();
      return;
    }
    requestAnimationFrame(() => {
      engine.resize();
      engine.start();
    });
  }
}
