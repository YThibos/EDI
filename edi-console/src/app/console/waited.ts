export function waitedSince(since: string, now: string | null): string {
  const minutes = Math.max(0, Math.floor(((now ? Date.parse(now) : Date.now()) - Date.parse(since)) / 60000));
  if (minutes === 0) {
    return 'under a minute';
  }
  if (minutes < 60) {
    return counted(minutes, 'minute');
  }
  if (minutes < 48 * 60) {
    const rest = minutes % 60;
    return counted(Math.floor(minutes / 60), 'hour') + (rest ? ` ${counted(rest, 'minute')}` : '');
  }
  return counted(Math.floor(minutes / (24 * 60)), 'day');
}

export function waitedHoursSince(since: string, now: string | null): string {
  const hours = Math.max(0, Math.floor(((now ? Date.parse(now) : Date.now()) - Date.parse(since)) / 3600000));
  if (hours === 0) {
    return 'under an hour';
  }
  return hours < 48 ? counted(hours, 'hour') : counted(Math.floor(hours / 24), 'day');
}

function counted(count: number, noun: string): string {
  return `${count} ${noun}${count === 1 ? '' : 's'}`;
}
