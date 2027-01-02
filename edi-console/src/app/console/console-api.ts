import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { Levels, PersonalityShown, personalityChange } from './personality';
import { AnswerToAnAsk, CheckedStep, GivenAnswer, PresenceChoice, Sitrep } from './sitrep';
import { SpeechSettingsShown } from './speech';
import { AnsweredRounds, TaskDetail, TaskPageName, WorkerDetail } from './task-detail';
import { Bridge } from '../bridge/bridge';
import { Fleet } from '../fleet/fleet';
import { WorkedWeek } from '../week/worked-week';

const CONSOLE_REQUEST = new HttpHeaders({ 'X-EDI-Console': '1' });

@Injectable({ providedIn: 'root' })
export class ConsoleApi {
  private readonly http = inject(HttpClient);

  sitrep(): Observable<Sitrep> {
    return this.http.get<Sitrep>('/api/sitrep');
  }

  task(task: string): Observable<TaskDetail> {
    return this.http.get<TaskDetail>(`/api/tasks/${encodeURIComponent(task)}`, { headers: { Accept: 'application/json' } });
  }

  worker(task: string): Observable<WorkerDetail> {
    return this.http.get<WorkerDetail>(`/api/tasks/${encodeURIComponent(task)}/worker`, { headers: { Accept: 'application/json' } });
  }

  fleet(): Observable<Fleet> {
    return this.http.get<Fleet>('/api/fleet', { headers: { Accept: 'application/json' } });
  }

  bridge(): Observable<Bridge> {
    return this.http.get<Bridge>('/api/bridge', { headers: { Accept: 'application/json' } });
  }

  week(from: string | null): Observable<WorkedWeek> {
    return this.http.get<WorkedWeek>('/api/week', { params: from ? { from } : {}, headers: { Accept: 'application/json' } });
  }

  taskPage(task: string, page: TaskPageName): Observable<string> {
    return this.http.get(`/api/tasks/${encodeURIComponent(task)}/pages/${page}`, { headers: { Accept: 'text/html' }, responseType: 'text' });
  }

  boardRounds(task: string): Observable<AnsweredRounds> {
    return this.http.get<AnsweredRounds>(`/api/tasks/${encodeURIComponent(task)}/board`, { headers: { Accept: 'application/json' } });
  }

  answer(decision: string, answer: GivenAnswer): Observable<string> {
    return this.http.post(`/api/decisions/${decision}/answer`, answer, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }

  askForARecheck(decision: string, note: string): Observable<string> {
    return this.http.post(`/api/decisions/${decision}/recheck`, { note }, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }

  tick(call: string): Observable<string> {
    return this.http.post(`/api/calls/${encodeURIComponent(call)}/tick`, null, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }

  answerAsk(step: string, answer: AnswerToAnAsk): Observable<string> {
    return this.http.post(`/api/calls/${encodeURIComponent(step)}/answer`, { answer }, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }

  checkedForYou(): Observable<CheckedStep[]> {
    return this.http.get<CheckedStep[]>('/api/checked-for-you');
  }

  putBack(step: string): Observable<string> {
    return this.http.post(`/api/calls/${encodeURIComponent(step)}/put-back`, null, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }

  choosePresence(mode: PresenceChoice): Observable<string> {
    return this.http.post('/api/presence', { mode }, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }

  goAway(mandate: string): Observable<string> {
    return this.http.post('/api/presence', { mode: 'away', mandate }, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }

  lookedAtThePage(): Observable<string> {
    return this.http.post('/api/captains-look', null, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }

  personality(): Observable<PersonalityShown> {
    return this.http.get<PersonalityShown>('/api/personality');
  }

  keepPersonality(levels: Levels): Observable<PersonalityShown> {
    return this.http.post<PersonalityShown>('/api/personality', { change: personalityChange(levels) }, { headers: CONSOLE_REQUEST });
  }

  speech(): Observable<SpeechSettingsShown> {
    return this.http.get<SpeechSettingsShown>('/api/speech');
  }

  switchSpeech(on: boolean): Observable<SpeechSettingsShown> {
    return this.http.post<SpeechSettingsShown>('/api/speech', { to: on ? 'on' : 'off' }, { headers: CONSOLE_REQUEST });
  }

  keepSpeech(change: string[]): Observable<SpeechSettingsShown> {
    return this.http.post<SpeechSettingsShown>('/api/speech', { change }, { headers: CONSOLE_REQUEST });
  }

  hearSpeech(change: string[]): Observable<SpeechSettingsShown> {
    return this.http.post<SpeechSettingsShown>('/api/speech/sample', { change }, { headers: CONSOLE_REQUEST });
  }

  signIn(token: string): Observable<unknown> {
    return this.http.post('/api/console/session', { token }, { headers: CONSOLE_REQUEST, responseType: 'text' });
  }
}
