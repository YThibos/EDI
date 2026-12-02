#!/usr/bin/env node
import { realpathSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

import { GitHub, Refusal, refusalsReported } from '../../../ops/backlog/backlog.mjs';
import { GRAALVM, pinsIn, springBootIn } from './pins.mjs';

const USAGE = 'Usage: versions.mjs [--repository DIRECTORY]';
const LATEST_RELEASES = 'releases?per_page=100';
const SPRING_BOOT = 'spring-projects/spring-boot';
const SYSTEM_REQUIREMENTS = 'documentation/spring-boot-docs/src/docs/antora/modules/ROOT/pages/system-requirements.adoc';
const HIGHEST_JAVA = /up to and including Java (\d+)/;
const GRAALVM_ARCHIVE = /^graalvm-community-jdk-(\d+)/;
const VERSION = /^(\d+(?:\.\d+)*)(?:[-.+]?(.+))?$/;
const TAG_LETTERS = /^[^\d]*/;

refusalsReported(() => upkeep(repositoryFrom(process.argv.slice(2))));

function upkeep(repository) {
    const pins = pinsIn(repository).map(withItsReleases);
    const upgrades = [...jdkUpgradeFor(graalVmAmong(pins), repository), ...pins.flatMap(newerStableRelease)];
    upgrades.forEach(upgrade => console.log(upgrade));
}

function repositoryFrom(args) {
    if (args.length === 0) {
        return resolve(dirname(realpathSync(fileURLToPath(import.meta.url))), '..', '..', '..');
    }
    if (args.length === 2 && args[0] === '--repository') {
        return resolve(args[1]);
    }
    throw new Refusal(USAGE);
}

function withItsReleases(pin) {
    const published = new GitHub(pin.repository).get(LATEST_RELEASES).filter(release => !release.draft && !release.prerelease);
    return { ...pin, releases: published };
}

function graalVmAmong(pins) {
    const graalVm = pins.find(pin => pin.repository === GRAALVM);
    if (graalVm === undefined) {
        throw new Refusal(`mise.toml pins no GraalVM Community from ${GRAALVM}, so the JDK line cannot be read.`);
    }
    return graalVm;
}

function jdkUpgradeFor(graalVm, repository) {
    const pinnedLine = pinnedJdkLineOf(graalVm);
    const onNewerLines = graalVm.releases.filter(isStableRelease).filter(release => jdkLineOf(release) > pinnedLine);
    if (onNewerLines.length === 0) {
        return [];
    }
    const springBoot = springBootIn(repository);
    const highestJava = highestJavaSupportedBy(springBoot);
    const build = newestBuildOf(onNewerLines.filter(release => jdkLineOf(release) <= highestJava));
    return build === undefined ? [] : [jdkUpgradeText({ build, springBoot, highestJava, graalVm, pinnedLine })];
}

function pinnedJdkLineOf(graalVm) {
    const pinned = graalVm.releases.find(release => release.tag_name === graalVm.tagPrefix + graalVm.version);
    if (pinned === undefined) {
        throw new Refusal(`${graalVm.name} ${graalVm.version} is not among the latest published releases of ${graalVm.repository}.`);
    }
    const line = jdkLineOf(pinned);
    if (line === undefined) {
        throw new Refusal(`${graalVm.name} ${graalVm.version} publishes no graalvm-community-jdk archive to read its JDK line from.`);
    }
    return line;
}

function jdkLineOf(release) {
    const line = release.assets?.map(asset => GRAALVM_ARCHIVE.exec(asset.name)?.[1]).find(found => found !== undefined);
    return line === undefined ? undefined : Number(line);
}

function isStableRelease(release) {
    return versionOf(release.tag_name.replace(TAG_LETTERS, ''))?.stable === true;
}

function versionOf(written) {
    const parsed = VERSION.exec(written);
    if (parsed === null) {
        return undefined;
    }
    return { written, numbers: parsed[1].split('.').map(Number), stable: parsed[2] === undefined };
}

function highestJavaSupportedBy(springBoot) {
    const requirements = new GitHub(SPRING_BOOT).get(`contents/${SYSTEM_REQUIREMENTS}?ref=v${springBoot}`);
    const highest = HIGHEST_JAVA.exec(Buffer.from(requirements.content, requirements.encoding).toString('utf8'))?.[1];
    if (highest === undefined) {
        throw new Refusal(`The system requirements of Spring Boot ${springBoot} name no highest supported Java version.`);
    }
    return Number(highest);
}

function newestBuildOf(releases) {
    return releases.toSorted((one, other) => jdkLineOf(other) - jdkLineOf(one) || Date.parse(other.published_at) - Date.parse(one.published_at))[0];
}

function jdkUpgradeText({ build, springBoot, highestJava, graalVm, pinnedLine }) {
    return `A JDK upgrade is possible: GraalVM Community ${build.tag_name} builds on JDK ${jdkLineOf(build)}, which Spring Boot ${springBoot} supports,`
        + ` up to and including Java ${highestJava}; mise.toml pins GraalVM Community ${graalVm.version} on JDK ${pinnedLine}.`;
}

function newerStableRelease(pin) {
    const pinned = pinnedVersionOf(pin);
    const newest = newestOf(stableVersionsComparableWith(pin));
    if (newest === undefined) {
        throw new Refusal(`${pin.name} has no stable release among the latest published releases of ${pin.repository}.`);
    }
    return isNewer(newest, pinned) ? [newerReleaseText(pin, newest)] : [];
}

function pinnedVersionOf(pin) {
    const pinned = versionOf(pin.version);
    if (pinned === undefined) {
        throw new Refusal(`${pin.file} pins ${pin.name} at ${pin.version}, which is no version to compare releases with.`);
    }
    return pinned;
}

function stableVersionsComparableWith(pin) {
    const releases = pin.repository === GRAALVM ? releasesOnThePinnedJdkLine(pin) : pin.releases;
    return releases
        .filter(release => release.tag_name.startsWith(pin.tagPrefix))
        .map(release => versionOf(release.tag_name.slice(pin.tagPrefix.length)))
        .filter(version => version?.stable === true);
}

function releasesOnThePinnedJdkLine(graalVm) {
    const pinnedLine = pinnedJdkLineOf(graalVm);
    return graalVm.releases.filter(release => jdkLineOf(release) === pinnedLine);
}

function newestOf(versions) {
    return versions.reduce((newest, version) => (newest === undefined || isNewer(version, newest) ? version : newest), undefined);
}

function isNewer(version, than) {
    const length = Math.max(version.numbers.length, than.numbers.length);
    for (let at = 0; at < length; at++) {
        const difference = (version.numbers[at] ?? 0) - (than.numbers[at] ?? 0);
        if (difference !== 0) {
            return difference > 0;
        }
    }
    return version.stable && !than.stable;
}

function newerReleaseText(pin, newest) {
    return `${pin.name} ${pin.version}, pinned in ${pin.file}, has a newer stable release: ${newest.written}.`;
}
