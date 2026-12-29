import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { App } from './app';
import { AuthService, Person } from './core/auth.service';

class FakeAuth {
  readonly signedIn = signal(false);
  readonly person = signal<Person | null>(null);
  readonly state = signal('signed-out');
  ready = () => Promise.resolve(this.state());
  openAccount = () => undefined;
  signOut = () => Promise.resolve();
}

@Component({ template: '' })
class Blank {}

describe('App', () => {
  let auth: FakeAuth;

  beforeEach(async () => {
    auth = new FakeAuth();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([{ path: '**', component: Blank }]), { provide: AuthService, useValue: auth }],
    }).compileComponents();
  });

  it('offers sign-in when nobody is signed in', async () => {
    const fixture = TestBed.createComponent(App);
    await TestBed.inject(Router).navigateByUrl('/sign-in');
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Meteor');
    expect(text).toContain('Sign in');
    expect(text).toContain('Get started');
    expect(text).not.toContain('Dashboard');
  });

  it('shows the navigation and who is signed in', async () => {
    auth.signedIn.set(true);
    auth.person.set({ id: 'user_1', name: 'Sam Lee', email: 'sam@example.com', imageUrl: null });
    const fixture = TestBed.createComponent(App);
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Dashboard');
    expect(text).toContain('Settings');
    expect(text).toContain('Sam Lee');
    expect(text).toContain('sam@example.com');
  });
});
