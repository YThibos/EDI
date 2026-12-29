package io.github.ythibos.edi.application.publish;

import java.nio.file.Path;

import io.github.ythibos.edi.domain.publish.RevisionRange;

record OutgoingWork(Path repository, RevisionRange outgoing) {
}
