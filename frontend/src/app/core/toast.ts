import { Injectable, signal } from '@angular/core';

/** A short message at the foot of the screen after an action. */
@Injectable({ providedIn: 'root' })
export class Toast {
  readonly text = signal('');
  private timer: ReturnType<typeof setTimeout> | undefined;

  show(text: string): void {
    this.text.set(text);
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.text.set(''), 3800);
  }
}
