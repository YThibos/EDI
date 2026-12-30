import { execFileSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';

export const PROJECT = 'EDI';

export const SESSION_MARKER = '[EDI session]';
export const PRIMARY_MARKER = '[EDI primary]';
export const APPROVED = 'captain-approved';
export const CLOUD = 'cloud-ok';
export const MACHINE = 'needs-captain-machine';
export const HELD = 'held';
export const SECURITY = 'security';
export const PRIORITIES = [
    { name: 'priority-1-urgent', description: 'Broken now, or a hard rule of the captain is broken, and work is harmed until it is fixed' },
    { name: 'priority-2-high', description: 'Costs the captain or the fleet daily: a repeated slip, a daily annoyance or a bug with a workaround' },
    { name: 'priority-3-normal', description: 'A clear gain in efficiency or quality, with no daily cost while it waits' },
    { name: 'priority-4-low', description: 'Worth doing, with no cost while it waits' },
    { name: 'priority-5-someday', description: 'An idea kept for later' },
];
export const DEFAULT_PRIORITY = PRIORITIES[3];
export const LABEL_DESCRIPTIONS = {
    ...Object.fromEntries(PRIORITIES.map(priority => [priority.name, priority.description])),
    [APPROVED]: "Approved on the captain's word; only the captain's account adds it",
    [CLOUD]: 'A cloud session may take it',
    [MACHINE]: "Needs the captain's machine",
    [HELD]: "Held until the captain's word; the reason is on the issue",
    [SECURITY]: 'A security finding',
};
export const SPEC_SECTIONS = ['Goal', 'Context', 'Acceptance criteria', 'Left out', 'Requirements from decisions and answers', 'Read first', 'How to verify'];
export const SECTIONS_THAT_SAY_SOMETHING = ['Left out'];
export const SPECIFYING_ITEM = 497;
export const OPTIONAL_SECTIONS = ['Research and measurements'];
export const HEADER_FIELDS = ['Kind', 'Source', 'Size'];

const PAGE = 100;
const KEYED_TITLE = /^(EDI-\d+) (.+)$/;
const CLOSING = /\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?)\s+#(\d+)\b/gi;

export class Refusal extends Error {}

export function refusalsReported(work) {
    try {
        work();
    } catch (failure) {
        if (!(failure instanceof Refusal)) {
            throw failure;
        }
        console.error(failure.message);
        process.exitCode = 1;
    }
}

export class GitHub {

    constructor(repository, environment = {}) {
        this.repository = repository;
        this.environment = environment;
    }

    static ofTheCheckout(named, directory = process.cwd()) {
        return new GitHub(named ?? process.env.GH_REPO ?? repositoryOfTheRemote(directory));
    }

    static ofTheEdiClone() {
        const clone = existingEdiClone();
        return new GitHub(repositoryOfTheRemote(clone), ghEnvironment(clone, hostOfTheRemote(clone)));
    }

    get(path) {
        return this.call('GET', path);
    }

    all(path) {
        const listed = [];
        for (let page = 1; ; page++) {
            const answer = this.get(`${path}${path.includes('?') ? '&' : '?'}per_page=${PAGE}&page=${page}`);
            listed.push(...answer);
            if (answer.length < PAGE) {
                return listed;
            }
        }
    }

    post(path, fields) {
        return this.call('POST', path, fields);
    }

    patch(path, fields) {
        return this.call('PATCH', path, fields);
    }

    delete(path) {
        return this.call('DELETE', path);
    }

    call(method, path, fields) {
        const route = `repos/${this.repository}/${path}`.replace(/\/$/, '');
        const args = ['api', '--method', method, route, ...(fields === undefined ? [] : ['--input', '-'])];
        const answer = command('gh', args, fields === undefined ? undefined : JSON.stringify(fields), this.environment);
        return answer.trim() === '' ? null : JSON.parse(answer);
    }
}

function existingEdiClone() {
    const clone = join(process.env.EDI_HOME ?? join(homedir(), '.edi'), 'projects', PROJECT);
    if (!existsSync(clone)) {
        throw new Refusal(`There is no EDI clone at ${clone} to name the EDI upstream: set EDI_HOME to the EDI home that holds it, or name the repository with --repo OWNER/NAME where the script takes one.`);
    }
    return clone;
}

export function repositoryOfTheRemote(directory) {
    const origin = command('git', ['-C', directory, 'remote', 'get-url', 'origin']).trim();
    const path = /([^/:]+)\/([^/]+?)(?:\.git)?\/?$/.exec(origin);
    if (!path) {
        throw new Refusal(`The origin ${origin} names no owner and repository; pass --repo OWNER/NAME.`);
    }
    return `${path[1]}/${path[2]}`;
}

function ghEnvironment(clone, host) {
    const account = pinnedAccount(clone, host);
    const prompts = { GH_PROMPT_DISABLED: '1' };
    return account ? { ...prompts, GH_TOKEN: command('gh', ['auth', 'token', '--hostname', host, '--user', account]).trim() } : prompts;
}

function hostOfTheRemote(clone) {
    return /^(?:https?:\/\/|git@)([^/:]+)/.exec(command('git', ['-C', clone, 'remote', 'get-url', 'origin']).trim())?.[1] ?? 'github.com';
}

function pinnedAccount(clone, host) {
    try {
        return command('git', ['-C', clone, 'config', '--local', '--get', `credential.https://${host}.ghPinUser`]).trim();
    } catch {
        return null;
    }
}

export function command(program, args, input, environment = {}) {
    try {
        return execFileSync(program, args, { encoding: 'utf8', input, maxBuffer: 256 * 1024 * 1024, env: { ...process.env, ...environment }, stdio: ['pipe', 'pipe', 'pipe'] });
    } catch (failure) {
        throw new Refusal(`${program} ${args.join(' ')} failed: ${(failure.stderr || failure.message).trim()}`);
    }
}

export function captainOf(github) {
    const owner = github.get('').owner;
    if (owner.type !== 'User') {
        throw new Refusal(`${github.repository} belongs to the organisation ${owner.login}, so the captain's account cannot be read from it; pass --captain LOGIN.`);
    }
    return owner.login;
}

export function keyOf(title) {
    return KEYED_TITLE.exec(title)?.[1];
}

export function plainTitleOf(title) {
    return KEYED_TITLE.exec(title)?.[2] ?? title;
}

export function labelsOf(issue) {
    return issue.labels.map(label => (typeof label === 'string' ? label : label.name));
}

export function priorityLabelsOf(issue) {
    return labelsOf(issue).filter(label => PRIORITIES.some(priority => priority.name === label));
}

export function priorityOf(issue) {
    const held = priorityLabelsOf(issue).map(label => PRIORITIES.findIndex(priority => priority.name === label));
    return held.length === 0 ? DEFAULT_PRIORITY : PRIORITIES[Math.min(...held)];
}

export function nextHigherPriorityOf(issue) {
    const level = PRIORITIES.indexOf(priorityOf(issue));
    return level === 0 ? null : PRIORITIES[level - 1];
}

export function approverOf(events) {
    let approver = null;
    for (const event of events) {
        if (event.label?.name !== APPROVED) {
            continue;
        }
        if (event.event === 'labeled') {
            approver = event.actor?.login ?? null;
        } else if (event.event === 'unlabeled') {
            approver = null;
        }
    }
    return approver;
}

export function stateOf(issue) {
    const labels = labelsOf(issue);
    if (labels.includes(HELD)) {
        return 'held';
    }
    if (labels.includes(MACHINE)) {
        return 'needs the captain\'s machine';
    }
    if (!labels.includes(APPROVED)) {
        return 'not approved';
    }
    return labels.includes(CLOUD) ? 'open' : 'not cloud-ok';
}

export function openBlockersOf(issue) {
    return issue.issue_dependencies_summary?.blocked_by ?? 0;
}

export function inPickupOrder(issues, blockersOf = {}) {
    const listed = new Set(issues.map(issue => issue.number));
    const waiting = new Map(issues.map(issue => [issue.number, new Set((blockersOf[issue.number] ?? []).filter(number => listed.has(number)))]));
    const ordered = [];
    let left = [...issues].sort(byPriorityThenDueDateThenNumber(effectivePriorities(issues, blockersOf)));
    while (left.length > 0) {
        const free = left.find(issue => waiting.get(issue.number).size === 0) ?? left[0];
        ordered.push(free);
        left = left.filter(issue => issue !== free);
        waiting.forEach(blockers => blockers.delete(free.number));
    }
    return ordered;
}

export function effectivePriorities(issues, blockersOf = {}) {
    const pulls = pullsOf(issues, blockersOf);
    return new Map(issues.map(issue => {
        const own = levelOf(issue);
        const pull = pulls.get(issue.number);
        return [issue.number, pull.level < own ? { priority: PRIORITIES[pull.level], by: pull.by } : { priority: PRIORITIES[own], by: null }];
    }));
}

function pullsOf(issues, blockersOf) {
    const pulls = new Map(issues.map(issue => [issue.number, stateOf(issue) === 'open' ? { level: levelOf(issue), by: issue.number } : { level: PRIORITIES.length, by: null }]));
    let changed = true;
    while (changed) {
        changed = false;
        for (const issue of issues) {
            changed = pulledForward(pulls, blockersOf[issue.number] ?? [], pulls.get(issue.number)) || changed;
        }
    }
    return pulls;
}

function pulledForward(pulls, blockers, pull) {
    let changed = false;
    for (const blocker of blockers.filter(number => pulls.has(number))) {
        if (isMoreUrgent(pull, pulls.get(blocker))) {
            pulls.set(blocker, pull);
            changed = true;
        }
    }
    return changed;
}

function isMoreUrgent(pull, other) {
    return pull.level < other.level || (pull.level === other.level && other.by !== null && pull.by < other.by);
}

function levelOf(issue) {
    return PRIORITIES.indexOf(priorityOf(issue));
}

function byPriorityThenDueDateThenNumber(effective) {
    return (one, other) => PRIORITIES.indexOf(effective.get(one.number).priority) - PRIORITIES.indexOf(effective.get(other.number).priority)
        || dueOf(one) - dueOf(other) || one.number - other.number;
}

function dueOf(issue) {
    if (!issue.milestone) {
        return Number.MAX_SAFE_INTEGER;
    }
    return issue.milestone.due_on ? Date.parse(issue.milestone.due_on) : Number.MAX_SAFE_INTEGER - 1;
}

export function claimsOf(pulls) {
    const claims = {};
    for (const pull of pulls) {
        for (const closing of `${pull.title}\n${pull.body ?? ''}`.matchAll(CLOSING)) {
            claims[closing[1]] ??= pull.number;
        }
    }
    return claims;
}

export function gapsOf(body) {
    const missing = missingSectionsOf(body);
    return [
        ...(missing.length > 0 ? [`lacks the sections ${missing.map(section => `"## ${section}"`).join(', ')}`] : []),
        ...(missing.includes('Acceptance criteria') || criteriaAreNumbered(body) ? [] : ['has acceptance criteria that are not a numbered list counting 1, 2, 3 and so on']),
    ];
}

export function specifiedFromOf(github) {
    const specifying = github.get(`issues/${SPECIFYING_ITEM}`);
    return specifying.state === 'closed' ? Date.parse(specifying.closed_at) : null;
}

function missingSectionsOf(body) {
    const sections = sectionBodiesOf(body);
    return SPEC_SECTIONS.filter(section => !sections.has(section)
        || (SECTIONS_THAT_SAY_SOMETHING.includes(section) && sections.get(section).every(line => line === '')));
}

function criteriaAreNumbered(body) {
    const criteria = (sectionBodiesOf(body).get('Acceptance criteria') ?? []).filter(line => /^(\d+\.|[-*+])\s/.test(line));
    return criteria.length > 0 && criteria.every((line, at) => Number.parseInt(line, 10) === at + 1 && /^\d+\.\s/.test(line));
}

function sectionBodiesOf(body) {
    let fenced = false;
    let current = null;
    const sections = new Map();
    for (const line of body.split('\n')) {
        fenced = /^\s*(```|~~~)/.test(line) ? !fenced : fenced;
        if (!fenced && line.startsWith('## ')) {
            current = [];
            sections.set(line.slice(3).trim(), current);
        } else if (current) {
            current.push(line.trimEnd());
        }
    }
    return sections;
}
