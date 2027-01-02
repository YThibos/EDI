#!/usr/bin/env node
import { spawn } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, openSync, readdirSync, readFileSync, rmSync, statSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { setTimeout as pause } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';
import { parseArgs } from 'node:util';

const USAGE = 'Usage: node ops/throwaway-console.mjs <directory> [--core <the edi-core jar or executable>]';
const BUILT_CORES = join(dirname(fileURLToPath(import.meta.url)), '..', 'edi-core', 'target');
const CORE_JAR = /^edi-core-[\d.]+\.jar$/;
const HANDED_ON = ['PATH', 'JAVA_HOME', 'LANG', 'LC_ALL', 'TZ', 'TMPDIR'];
const PATIENCE_MS = 90_000;
const BETWEEN_LOOKS_MS = 200;
const LAST_LINES = 20;

try {
  await openAThrowawayConsole(askedFor(process.argv.slice(2)));
} catch (refused) {
  console.error(refused.message);
  process.exit(1);
}

async function openAThrowawayConsole({ directory, core }) {
  const home = mkdtempSync(join(directory, 'throwaway-home-'));
  try {
    await serveUntilStopped(home, core);
  } finally {
    rmSync(home, { recursive: true, force: true });
  }
}

async function serveUntilStopped(home, core) {
  const running = startedIn(home, core);
  const ended = theEndOf(running);
  const stop = stoppedWithThisScript(running);
  try {
    await theStartOf(running);
    await handOutSignInLinks(home, running);
  } catch (refused) {
    running.kill();
    await ended;
    if (!stop.asked) throw refused;
  }
  await ended;
  if (!stop.asked) throw endedByItself(home);
}

async function handOutSignInLinks(home, running) {
  const opened = await theConsoleOf(home, running);
  const signInLink = await signInLinkTo(opened);
  process.on('SIGUSR2', () =>
    signInLinkTo(opened).then(
      (link) => console.log(`Sign in: ${link}`),
      (refused) => console.error(refused.message),
    ),
  );
  sayWhereItIs(home, opened, signInLink);
}

function askedFor(words) {
  const { values, positionals } = parseArgs({ args: words, options: { core: { type: 'string' } }, allowPositionals: true });
  if (positionals.length !== 1 || !isADirectory(positionals[0])) {
    throw new Error(`${USAGE}\nThe directory exists, and the throwaway home is made inside it.`);
  }
  return { directory: resolve(positionals[0]), core: values.core ? resolve(values.core) : theBuiltCore() };
}

function isADirectory(path) {
  return existsSync(path) && statSync(path).isDirectory();
}

function theBuiltCore() {
  const jar = existsSync(BUILT_CORES) && readdirSync(BUILT_CORES).find((name) => CORE_JAR.test(name));
  if (!jar) {
    throw new Error('No core is built here yet: run ./mvnw -pl edi-core -am package -DskipTests first, or name one with --core.');
  }
  return join(BUILT_CORES, jar);
}

function startedIn(home, core) {
  const userHome = join(home, 'user-home');
  mkdirSync(userHome);
  const log = openSync(join(home, 'core.log'), 'a');
  const [program, ...opening] = core.endsWith('.jar') ? [java(), `-Duser.home=${userHome}`, '-jar', core] : [core, `-Duser.home=${userHome}`];
  return spawn(program, [...opening, ...keptAwayFromThisMachine(home)], { cwd: home, env: environmentOf(home, userHome), stdio: ['ignore', log, log] });
}

function java() {
  return process.env.JAVA_HOME ? join(process.env.JAVA_HOME, 'bin', 'java') : 'java';
}

function keptAwayFromThisMachine(home) {
  const nothing = join(home, 'nothing');
  return [
    `--edi.workers.socket=throwaway-${process.pid}`,
    `--edi.workers.claude-code=${nothing}`,
    `--edi.workers.mise=${nothing}`,
    `--edi.console.windows-directory=${nothing}`,
    '--edi.console.desktop-display=',
  ];
}

function environmentOf(home, userHome) {
  const handedOn = Object.fromEntries(HANDED_ON.filter((name) => process.env[name]).map((name) => [name, process.env[name]]));
  return { ...handedOn, HOME: userHome, EDI_HOME: home, EDI_WORKERS_DIRECTORY: join(home, 'workers'), SERVER_PORT: '0' };
}

function theEndOf(running) {
  return new Promise((ended) => {
    running.on('error', ended);
    running.on('close', ended);
  });
}

function theStartOf(running) {
  return new Promise((started, refused) => {
    running.on('spawn', started);
    running.on('error', (reason) => refused(new Error(`The core could not be started: ${reason.message}`)));
  });
}

function stoppedWithThisScript(running) {
  const stop = { asked: false };
  for (const signal of ['SIGINT', 'SIGTERM', 'SIGHUP']) {
    process.on(signal, () => {
      stop.asked = true;
      running.kill();
    });
  }
  return stop;
}

function endedByItself(home) {
  const lastLines = readFileSync(join(home, 'core.log'), 'utf8').trimEnd().split('\n').slice(-LAST_LINES);
  return new Error(`The core ended by itself:\n${lastLines.join('\n')}`);
}

async function theConsoleOf(home, running) {
  const deadline = Date.now() + PATIENCE_MS;
  while (Date.now() < deadline) {
    if (hasEnded(running)) throw endedByItself(home);
    const port = recordedIn(home, 'core.port');
    const address = `http://127.0.0.1:${port}`;
    if (port && (await answers(address))) return { address, home };
    await pause(BETWEEN_LOOKS_MS);
  }
  throw new Error(`The core did not answer within ${PATIENCE_MS / 1000} seconds.`);
}

function hasEnded(running) {
  return running.exitCode !== null || running.signalCode !== null;
}

function recordedIn(home, file) {
  const path = join(home, 'state', file);
  return existsSync(path) ? readFileSync(path, 'utf8').trim() : '';
}

async function answers(address) {
  try {
    return (await fetch(`${address}/api/health`)).ok;
  } catch {
    return false;
  }
}

async function signInLinkTo({ address, home }) {
  const opening = await fetch(`${address}/api/console/open`, {
    method: 'POST',
    headers: {
      Accept: 'application/json',
      Authorization: `Bearer ${recordedIn(home, 'core.token')}`,
      'EDI-Primary-Launch-Key': recordedIn(home, 'primary-launch.key'),
    },
  });
  if (!opening.ok) {
    throw new Error(`The core gave no sign-in link: ${(await opening.text()).trim()}`);
  }
  return (await opening.json()).signInLink;
}

function sayWhereItIs(home, { address }, signInLink) {
  console.log(`Home: ${home}
Console: ${address}/
Sign in: ${signInLink}
The link signs in once, within two minutes; kill -USR2 ${process.pid} prints a new one, and kill ${process.pid} stops the core and deletes its home.`);
}
