import { Routes, UrlMatchResult, UrlSegment } from '@angular/router';

import { LandedView } from './landed/landed-view';
import { SignInPage } from './sign-in/sign-in-page';
import { SitrepPage } from './sitrep/sitrep-page';
import { TaskPanel } from './task/task-panel';
import { WeekView } from './week/week-view';
import { EmptyView } from './views/empty-view';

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
  { path: 'fleet', component: EmptyView, title: 'FLEET · EDI', data: { view: 'Fleet', shows: 'the workers, my health and the usage' } },
  { path: 'week', component: WeekView, title: 'WEEK · EDI' },
  { path: 'landed', component: LandedView, title: 'LANDED · EDI' },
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
