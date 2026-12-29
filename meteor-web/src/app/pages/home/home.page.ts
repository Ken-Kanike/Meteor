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

@Component({
  selector: 'app-home',
  imports: [RouterLink, Icon, ApiStatus],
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

  protected readonly steps = [
    {
      icon: 'shield',
      title: 'Prove the site is yours',
      text: 'Add a DNS record or a small file. Meteor refuses to send load anywhere else.',
    },
    {
      icon: 'sparkles',
      title: 'Describe the test',
      text: 'Give it your OpenAPI file and a goal, or upload a .jmx you already have.',
    },
    {
      icon: 'rocket',
      title: 'Launch from your machine',
      text: 'One Docker command starts the runner. All the traffic comes from you.',
    },
    {
      icon: 'chart',
      title: 'Read what happened',
      text: 'Watch response times as they arrive, then get a report on what slowed down.',
    },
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
