import { Component, effect, inject } from '@angular/core';
import { Router } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-home',
  imports: [MatButtonModule, MatIconModule],
  templateUrl: './home.page.html',
  styleUrl: './home.page.scss',
})
export class HomePage {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  constructor() {
    // A signed-in user landing here, such as straight after GitHub sign-in, goes to the dashboard.
    effect(() => {
      if (this.auth.signedIn()) {
        this.router.navigateByUrl('/dashboard');
      }
    });
  }
}
