import { shipTime } from './stardate';

export const STOPPED_ON_AN_ERROR = 'stopped on an error';

export function stoppedOnAnErrorSince(stoppedAt: string, zone: string): string {
  return `${STOPPED_ON_AN_ERROR} since ${shipTime(stoppedAt, zone)}`;
}
