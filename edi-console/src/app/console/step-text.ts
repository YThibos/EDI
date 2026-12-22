import { Component, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { StepPiece } from './sitrep';

@Component({
  selector: 'app-step-text',
  imports: [RouterLink],
  templateUrl: './step-text.html',
  styleUrl: './step-text.css',
})
export class StepText {
  readonly pieces = input.required<StepPiece[]>();

  protected readonly copied = signal<string | null>(null);
  protected readonly uncopied = signal<string | null>(null);

  protected async copy(address: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(address);
      this.copied.set(address);
      this.uncopied.set(null);
    } catch {
      this.uncopied.set(address);
    }
  }
}
