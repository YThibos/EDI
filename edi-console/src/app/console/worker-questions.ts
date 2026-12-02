import { WorkerQuestion } from './sitrep';
import { waitedSince } from './waited';

export function questionsByTask(questions: WorkerQuestion[]): Map<string, WorkerQuestion> {
  return new Map(questions.map((question) => [question.task, question]));
}

export function askedOfMe(question: WorkerQuestion, now: string | null): string {
  return `waiting on me for ${waitedSince(question.askedAt, now)}: ${question.question}`;
}
