import { Injectable, signal } from '@angular/core';
import { ShotName } from './shots';

/** What the background scene should show. Pages set it; the stage draws it. */
@Injectable({ providedIn: 'root' })
export class SpaceService {
  readonly shot = signal<ShotName>('hero');
  /** Whether the scene is on screen. It pauses when the page scrolls past it. */
  readonly inView = signal(true);
  /** How much of the scene has loaded, from 0 to 1. */
  readonly progress = signal(0);
}
