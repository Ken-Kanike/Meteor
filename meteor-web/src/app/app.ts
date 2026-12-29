import { Component, HostListener, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { AuthService } from './core/auth.service';
import { ServerWake } from './core/server-wake';
import { ThemeService } from './core/theme.service';
import { Icon } from './shared/icon';
import { Logo } from './shared/logo';
import { SpaceService } from './space/space.service';
import { SpaceStage } from './space/space-stage';

/** Pages anyone can open. They sit in front of the space scene; every other page is the signed-in app. */
const PUBLIC_PAGES = /^\/(sign-in|sign-up)?($|[?#])/;

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, Icon, Logo, SpaceStage],
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly theme = inject(ThemeService);
  private readonly router = inject(Router);
  protected readonly space = inject(SpaceService);
  protected readonly wake = inject(ServerWake);
  protected readonly menuOpen = signal(false);
  protected readonly accountOpen = signal(false);
  /** Which frame to draw. Empty until the first page is ready, so the app never flashes the wrong one. */
  protected readonly page = signal<'' | 'public' | 'app'>('');
  protected readonly year = new Date().getFullYear();

  protected readonly nav = [
    { path: '/dashboard', label: 'Dashboard', icon: 'dashboard' },
    { path: '/hosts', label: 'Hosts', icon: 'hosts' },
    { path: '/plans', label: 'Plans', icon: 'plans' },
    { path: '/runs', label: 'Runs', icon: 'runs' },
    { path: '/settings', label: 'Settings', icon: 'settings' },
  ];

  constructor() {
    this.auth.ready();
    this.router.events.subscribe((event) => {
      if (event instanceof NavigationEnd) {
        this.menuOpen.set(false);
        this.accountOpen.set(false);
        const open = PUBLIC_PAGES.test(event.urlAfterRedirects);
        this.page.set(open ? 'public' : 'app');
        this.theme.onPublicPage(open);
      }
    });
  }

  @HostListener('document:keydown.escape')
  protected closeMenus(): void {
    this.menuOpen.set(false);
    this.accountOpen.set(false);
  }

  async signOut(): Promise<void> {
    await this.auth.signOut();
    this.router.navigateByUrl('/');
  }
}
