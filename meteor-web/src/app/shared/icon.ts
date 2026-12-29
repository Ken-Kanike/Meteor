import { Component, computed, input } from '@angular/core';

/** Simple line icons drawn on a 24-unit grid, so the app needs no icon font. */
const PATHS: Record<string, string> = {
  dashboard: 'M4 4h7v7H4zM13 4h7v4h-7zM13 10h7v10h-7zM4 13h7v7H4z',
  hosts: 'M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M3 12h18M12 3c2.5 2.6 3.8 5.6 3.8 9s-1.3 6.4-3.8 9c-2.5-2.6-3.8-5.6-3.8-9S9.5 5.6 12 3',
  plans: 'M7 3h7l5 5v13H7zM14 3v5h5M10 13h6M10 17h6',
  runs: 'M3 12h4l3-8 4 16 3-8h4',
  settings: 'M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0M16 4v4M10 10v4M18 16v4',
  key: 'M8 14a4 4 0 1 0 0-8a4 4 0 1 0 0 8M11 11l9 9M16 16l2-2M18 18l2-2',
  sun: 'M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4',
  moon: 'M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5',
  plus: 'M12 5v14M5 12h14',
  logout: 'M15 4h4v16h-4M10 8l-4 4 4 4M6 12h10',
  user: 'M12 12a4 4 0 1 0 0-8a4 4 0 1 0 0 8M4 21c0-4 3.6-6 8-6s8 2 8 6',
  check: 'M5 12l4 4 10-10',
  shield: 'M12 3l8 3v6c0 4.5-3.4 8-8 9c-4.6-1-8-4.5-8-9V6z M9 12l2 2 4-4',
  sparkles: 'M12 3l1.8 4.7L18.5 9.5l-4.7 1.8L12 16l-1.8-4.7L5.5 9.5l4.7-1.8zM19 15l.8 2.2 2.2.8-2.2.8L19 21l-.8-2.2-2.2-.8 2.2-.8z',
  terminal: 'M4 5h16v14H4zM7 9l3 3-3 3M12 15h5',
  chart: 'M4 20V4M4 20h16M8 16v-5M12 16V8M16 16v-3',
  play: 'M7 5l12 7-12 7z',
  stop: 'M7 7h10v10H7z',
  download: 'M12 4v11M7 10l5 5 5-5M5 20h14',
  trash: 'M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13',
  copy: 'M9 9h11v11H9zM5 15H4V4h11v1',
  arrowLeft: 'M19 12H5M11 6l-6 6 6 6',
  arrowRight: 'M5 12h14M13 6l6 6-6 6',
  arrowUpRight: 'M7 17L17 7M9 7h8v8',
  arrowDown: 'M12 5v14M6 13l6 6 6-6',
  rocket: 'M13.5 15.5l-5-5C10 6.500 14 3.500 20.500 3.500C20.500 10 17.500 14 13.500 15.500M8.500 10.500L5 10.500L3.500 13L7 13.500M13.500 15.500L13.500 19L11 20.500L10.500 17M15 7.600a1.400 1.400 0 1 0 0 2.800a1.400 1.400 0 1 0 0-2.800M6 16.500c-1.400.7-1.800 2-2 3.500c1.500-.2 2.800-.6 3.500-2',
  orbit: 'M12 7a5 5 0 1 0 0 10a5 5 0 1 0 0-10M7.300 13.700C4.200 16.300 2.500 18.700 3.200 19.700C4.100 21 9.200 18.700 14.200 14.700C19.200 10.700 22 6.300 20.900 4.700C20.200 3.700 17.600 4.500 14.700 6.200',
  menu: 'M4 6h16M4 12h16M4 18h16',
  close: 'M6 6l12 12M18 6L6 18',
  upload: 'M12 20V9M7 14l5-5 5 5M5 4h14',
  alert: 'M12 3l10 18H2zM12 10v4M12 17v.5',
  clock: 'M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 7v5l3 2',
  github: 'M9 19c-4 1.3-4-2-6-2.5M15 21v-3.5c0-1 .1-1.4-.5-2c2.8-.3 5.5-1.4 5.5-6a4.6 4.6 0 0 0-1.3-3.2a4.2 4.2 0 0 0-.1-3.2s-1.1-.3-3.5 1.3a12 12 0 0 0-6.2 0C6.5 2.8 5.4 3.1 5.4 3.1a4.2 4.2 0 0 0-.1 3.2A4.6 4.6 0 0 0 4 9.5c0 4.6 2.7 5.7 5.5 6c-.6.6-.6 1.2-.5 2V21',
  bolt: 'M13 2L4 14h7l-1 8 9-12h-7z',
  external: 'M14 4h6v6M20 4l-9 9M18 14v6H4V6h6',
};

/** An inline SVG icon. Decorative by default; give it a label when it stands alone. */
@Component({
  selector: 'app-icon',
  template: `<svg
    viewBox="0 0 24 24"
    [attr.width]="size()"
    [attr.height]="size()"
    fill="none"
    stroke="currentColor"
    stroke-width="1.8"
    stroke-linecap="round"
    stroke-linejoin="round"
    [attr.aria-hidden]="label() ? null : 'true'"
    [attr.aria-label]="label()"
    [attr.role]="label() ? 'img' : null"
  >
    <path [attr.d]="path()" />
  </svg>`,
  styles: `
    :host { display: inline-flex; line-height: 0; flex: none; }
  `,
})
export class Icon {
  readonly name = input.required<string>();
  readonly size = input(18);
  readonly label = input<string | null>(null);
  protected readonly path = computed(() => PATHS[this.name()] ?? '');
}
