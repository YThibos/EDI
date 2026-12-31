import { Component, input } from '@angular/core';

import { UpdateLine as UpdateLineShown } from './sitrep';

@Component({
  selector: 'app-update-line',
  templateUrl: './update-line.html',
  styleUrl: './update-line.css',
})
export class UpdateLine {
  readonly update = input.required<UpdateLineShown>();
}
