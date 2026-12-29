import { Component } from '@angular/core';

/** Meteor's mark: a bright head with a trail. */
@Component({
  selector: 'app-logo',
  template: `<svg viewBox="0 0 32 32" width="28" height="28" aria-hidden="true">
    <defs>
      <linearGradient id="meteor-trail" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0" stop-color="#a78bfa" stop-opacity="0" />
        <stop offset="1" stop-color="#6d5dfc" />
      </linearGradient>
      <linearGradient id="meteor-head" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0" stop-color="#c4b5fd" />
        <stop offset="1" stop-color="#6d5dfc" />
      </linearGradient>
    </defs>
    <rect width="32" height="32" rx="9" fill="#14122b" />
    <path d="M5 6 L19 18" stroke="url(#meteor-trail)" stroke-width="3.2" stroke-linecap="round" />
    <path d="M9 4 L19.5 14" stroke="url(#meteor-trail)" stroke-width="1.6" stroke-linecap="round" opacity="0.7" />
    <path d="M4 11 L14.5 21" stroke="url(#meteor-trail)" stroke-width="1.6" stroke-linecap="round" opacity="0.7" />
    <circle cx="21" cy="20" r="5.5" fill="url(#meteor-head)" />
    <circle cx="19.6" cy="18.6" r="1.6" fill="#fff" opacity="0.85" />
  </svg>`,
  styles: `:host { display: inline-flex; }`,
})
export class Logo {}
