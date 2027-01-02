import { Routes, UrlMatchResult, UrlSegment } from '@angular/router';

import { BridgeView } from './bridge/bridge-view';
import { FleetView } from './fleet/fleet-view';
import { LandedView } from './landed/landed-view';
import { SignInPage } from './sign-in/sign-in-page';
import { SitrepPage } from './sitrep/sitrep-page';
import { TaskPanel } from './task/task-panel';
import { WeekView } from './week/week-view';

export const routes: Routes = [
  {
    path: '',
    component: SitrepPage,
    title: 'SITREP · EDI',
    children: [
      { path: '', children: [] },
      { matcher: taskPanelAddress, component: TaskPanel },
    ],
  },
  { path: 'fleet', component: FleetView, title: 'FLEET · EDI' },
  { path: 'week', component: WeekView, title: 'WEEK · EDI' },
  { path: 'landed', component: LandedView, title: 'LANDED · EDI' },
  { path: 'bridge', component: BridgeView, title: 'BRIDGE · EDI' },
  { path: 'login', component: SignInPage, title: 'Sign in · EDI' },
  { path: '**', redirectTo: '' },
];

export function taskPanelAddress(segments: UrlSegment[]): UrlMatchResult | null {
  const [task, id, tab, ...beyond] = segments;
  if (task?.path !== 'task' || !id || beyond.length) {
    return null;
  }
  return { consumed: segments, posParams: tab ? { id, tab } : { id } };
}
