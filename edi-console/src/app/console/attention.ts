import { Injectable, inject } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { Router, TitleStrategy } from '@angular/router';

import { Sitrep } from './sitrep';
import { BoxOfSteps, openStepsOf } from './waiting';

const ASKED = 'edi.console.notifications-asked';

interface News {
  tag: string;
  text: string;
  tells: string[];
}

@Injectable({ providedIn: 'root' })
export class Attention {
  private readonly title = inject(Title);
  private readonly router = inject(Router);
  private readonly titles = inject(TitleStrategy);
  private seen: Set<string> | null = null;
  private asked = false;

  follow(sitrep: Sitrep, waiting: number): void {
    this.title.setTitle(countedOnto(this.viewOnScreen(), waiting));
    this.announceNews(sitrep);
  }

  askOnce(): void {
    if (this.asked || typeof Notification === 'undefined' || Notification.permission !== 'default' || alreadyAsked()) {
      return;
    }
    this.asked = true;
    rememberAsking();
    Promise.resolve(Notification.requestPermission()).catch(() => undefined);
  }

  private viewOnScreen(): string {
    return this.titles.buildTitle(this.router.routerState.snapshot) ?? '';
  }

  private announceNews(sitrep: Sitrep): void {
    const news = newsIn(sitrep);
    const seen = this.seen;
    if (seen) {
      news.filter((item) => item.tells.some((told) => !seen.has(told))).forEach(announce);
    }
    this.seen = new Set(news.flatMap((item) => item.tells));
  }
}

function countedOnto(view: string, waiting: number): string {
  return waiting > 0 ? `(${waiting}) ${view}` : view;
}

function newsIn(sitrep: Sitrep): News[] {
  return [
    ...sitrep.decisions.map((card) => newsOfOne(`decision:${card.number}`, `I need your decision on ${card.number}: ${card.title}`)),
    ...sitrep.reviews.map((review) => newsOfOne(`review:${review.url}`, `I have ${review.title} ready for your review.`)),
    ...sitrep.mergedDeliveries.map((delivery) => newsOfABox(delivery, `Yours after the merge of ${delivery.title}: ${stepsWaiting(delivery)}.`)),
    ...sitrep.tickets.map((ticket) => newsOfABox(ticket, `Yours after the merges of ${ticket.key}: ${stepsWaiting(ticket)}.`)),
    ...sitrep.asks.map((ask) => newsOfOne(ask.step.call, `I ask your word after the merge of ${ask.title}: ${ask.step.text}`)),
  ];
}

function newsOfOne(id: string, text: string): News {
  return { tag: id, text, tells: [id] };
}

function newsOfABox(box: BoxOfSteps, text: string): News {
  return { tag: box.call, text, tells: openStepsOf(box).map((step) => step.call) };
}

function stepsWaiting(box: BoxOfSteps): string {
  const open = openStepsOf(box).length;
  return open === 1 ? '1 step waits on you' : `${open} steps wait on you`;
}

function announce(item: News): void {
  if (typeof Notification === 'undefined' || Notification.permission !== 'granted') {
    return;
  }
  try {
    new Notification('EDI', { body: item.text, tag: item.tag });
  } catch {
    return;
  }
}

function alreadyAsked(): boolean {
  try {
    return localStorage.getItem(ASKED) !== null;
  } catch {
    return false;
  }
}

function rememberAsking(): void {
  try {
    localStorage.setItem(ASKED, 'yes');
  } catch {
    return;
  }
}
