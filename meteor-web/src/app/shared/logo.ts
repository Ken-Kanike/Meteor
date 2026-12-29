import { Component, input } from '@angular/core';

/** Meteor's mark. The colours come from the theme, so it stays readable on light pages. */
@Component({
  selector: 'app-logo',
  template: `<svg viewBox="100 55 1010 810" [attr.height]="size()" [attr.width]="size() * 1.247" aria-hidden="true">
    <defs>
<linearGradient id="meteor-r" x1="330" y1="230" x2="820" y2="790" gradientUnits="userSpaceOnUse">
    <stop offset="0" style="stop-color:var(--mark-0,#e6fafd)"/>
    <stop offset=".52" style="stop-color:var(--mark-1,#b0c4f3)"/>
    <stop offset="1" style="stop-color:var(--mark-2,#a585ee)"/>
    </linearGradient>
<linearGradient id="meteor-t" x1="958" y1="218" x2="130" y2="836" gradientUnits="userSpaceOnUse">
    <stop offset="0" style="stop-color:var(--mark-3,#f4feff)"/>
    <stop offset=".3" style="stop-color:var(--mark-4,#d3effb)"/>
    <stop offset=".62" style="stop-color:var(--mark-5,#a9b5f0)"/>
    <stop offset="1" stop-color="#7d5fd0" stop-opacity=".15"/>
    </linearGradient>
<radialGradient id="meteor-g">
    <stop offset="0" stop-color="#bfe6ff" stop-opacity=".75"/>
    <stop offset="1" stop-color="#7fb4ff" stop-opacity="0"/>
    </radialGradient>
<radialGradient id="meteor-f" cx="958" cy="218" r="230" gradientUnits="userSpaceOnUse">
    <stop offset=".62" stop-color="#000"/>
    <stop offset="1" stop-color="#fff"/>
    </radialGradient>
<mask id="meteor-m" maskUnits="userSpaceOnUse" x="200" y="100" width="820" height="780">
    <rect x="200" y="100" width="820" height="780" fill="url(#meteor-f)"/>
    <path d="M130 836 958 218" stroke="#000" stroke-width="78"/>
    </mask>
</defs>
    <circle cx="958" cy="218" r="150" fill="url(#meteor-g)"/>
    <path fill="url(#meteor-r)" fill-rule="evenodd" mask="url(#meteor-m)" d="M278 484A334 334 0 1 0 946 484A334 334 0 1 0 278 484ZM345 459A293 293 0 1 1 931 459A293 293 0 1 1 345 459Z"/>
    <path fill="url(#meteor-t)" d="M126 840 929 209 959 249Z"/>
    <path style="fill:var(--mark-6,#f6feff)" d="M1086.0 218.0L982.9 207.7L1028.7 147.3L968.3 193.1L958.0 80.0L947.7 193.1L887.3 147.3L933.1 207.7L824.0 218.0L933.1 228.3L892.9 283.1L947.7 242.9L958.0 356.0L968.3 242.9L1028.7 288.7L982.9 228.3Z"/>
  </svg>`,
  styles: `:host { display: inline-flex; flex: none; }`,
})
export class Logo {
  readonly size = input(30);
}
