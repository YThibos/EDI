import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { Refusal } from '../../../ops/backlog/backlog.mjs';

export const GRAALVM = 'graalvm/graalvm-ce-builds';

const MISE = 'mise.toml';
const MAVEN_WRAPPER = '.mvn/wrapper/maven-wrapper.properties';
const POM = 'pom.xml';
const CORE_TOOL_REPOSITORIES = { node: 'nodejs/node' };
const RELEASED_FROM_GITHUB = /^(?:github|aqua):([^/]+\/[^/@]+)$/;
const DEFAULT_TAG_PREFIX = 'v';
const SECTION = /^\[(.+)\]$/;
const SETTING = /^("[^"]*"|[^\s=]+)\s*=\s*"([^"]*)"$/;
const SECTION_KEY = /"([^"]*)"|([^.\s]+)/g;
const MAVEN_DISTRIBUTION = /^distributionUrl=.*\/apache-maven\/([^/]+)\//m;
const SPRING_BOOT_PARENT = /<parent>(?:(?!<\/parent>)[\s\S])*<artifactId>spring-boot-starter-parent<\/artifactId>(?:(?!<\/parent>)[\s\S])*<version>([^<]+)<\/version>/;

export function pinsIn(repository) {
    return [...miseToolsIn(repository), mavenOfTheWrapper(repository)];
}

export function springBootIn(repository) {
    const version = SPRING_BOOT_PARENT.exec(readFileSync(join(repository, POM), 'utf8'))?.[1];
    if (version === undefined) {
        throw new Refusal(`${POM} names no spring-boot-starter-parent version.`);
    }
    return version;
}

function miseToolsIn(repository) {
    return settingsOfTheTools(readFileSync(join(repository, MISE), 'utf8'))
        .map(([tool, settings]) => miseTool(tool, settings));
}

function settingsOfTheTools(text) {
    const tools = new Map();
    let section = [];
    for (const line of text.split('\n').map(written => written.trim()).filter(written => written !== '' && !written.startsWith('#'))) {
        const header = SECTION.exec(line);
        if (header) {
            section = keysOf(header[1]);
            continue;
        }
        const setting = SETTING.exec(line);
        if (setting && section.length === 1 && section[0] === 'tools') {
            tools.set(unquoted(setting[1]), { version: setting[2] });
        } else if (setting && section.length === 2 && section[0] === 'tools') {
            tools.set(section[1], { ...tools.get(section[1]), [unquoted(setting[1])]: setting[2] });
        }
    }
    return [...tools];
}

function keysOf(header) {
    return [...header.matchAll(SECTION_KEY)].map(key => key[1] ?? key[2]);
}

function unquoted(key) {
    return key.replace(/^"(.*)"$/, '$1');
}

function miseTool(tool, settings) {
    if (settings.version === undefined) {
        throw new Refusal(`${MISE} pins ${tool} with no version.`);
    }
    return {
        name: tool,
        version: settings.version,
        file: MISE,
        repository: repositoryOfTheTool(tool),
        tagPrefix: settings.version_prefix ?? DEFAULT_TAG_PREFIX,
    };
}

function repositoryOfTheTool(tool) {
    const repository = RELEASED_FROM_GITHUB.exec(tool)?.[1] ?? CORE_TOOL_REPOSITORIES[tool];
    if (repository === undefined) {
        throw new Refusal(`${MISE} pins ${tool}, whose releases the upkeep cannot find; name its GitHub repository in CORE_TOOL_REPOSITORIES of claude/skills/edi-upkeep/pins.mjs.`);
    }
    return repository;
}

function mavenOfTheWrapper(repository) {
    const version = MAVEN_DISTRIBUTION.exec(readFileSync(join(repository, MAVEN_WRAPPER), 'utf8'))?.[1];
    if (version === undefined) {
        throw new Refusal(`${MAVEN_WRAPPER} names no Apache Maven distribution.`);
    }
    return { name: 'Maven', version, file: MAVEN_WRAPPER, repository: 'apache/maven', tagPrefix: 'maven-' };
}
