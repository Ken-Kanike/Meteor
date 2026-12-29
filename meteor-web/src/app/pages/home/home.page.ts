import {
  Component,
  DestroyRef,
  ElementRef,
  afterNextRender,
  inject,
  viewChild,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { Icon } from '../../shared/icon';
import { SpaceService } from '../../space/space.service';
import { ApiStatus } from './api-status';
import { Knee } from './knee';

@Component({
  selector: 'app-home',
  imports: [RouterLink, Icon, ApiStatus, Knee],
  templateUrl: './home.page.html',
  styleUrl: './home.page.scss',
})
export class HomePage {
  protected readonly auth = inject(AuthService);
  protected readonly space = inject(SpaceService);
  private readonly hero = viewChild.required<ElementRef<HTMLElement>>('hero');

  /** The limits every hosted run has; they match RunCaps in meteor-core. */
  protected readonly limits = [
    { icon: 'rocket', value: '500', label: 'Users at once' },
    { icon: 'clock', value: '30 min', label: 'Longest run' },
    { icon: 'shield', value: '50%', label: 'Errors stop a run' },
    { icon: 'orbit', value: 'Free', label: 'Open source' },
  ];

  constructor() {
    this.space.shot.set('hero');
    const destroyRef = inject(DestroyRef);
    afterNextRender(() => {
      const watcher = new IntersectionObserver(([entry]) =>
        this.space.inView.set(entry.isIntersecting),
      );
      watcher.observe(this.hero().nativeElement);
      destroyRef.onDestroy(() => {
        watcher.disconnect();
        this.space.inView.set(true);
      });
    });
  }
}
