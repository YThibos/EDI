import { Component, input, output } from '@angular/core';

import { PersonalityDesk } from './personality-desk';
import { SpeechDesk } from './speech-desk';

@Component({
  selector: 'app-settings-panel',
  imports: [PersonalityDesk, SpeechDesk],
  templateUrl: './settings-panel.html',
  styleUrl: './settings-panel.css',
})
export class SettingsPanel {
  readonly demoHolds = input(false);
  readonly closed = output<void>();
}
