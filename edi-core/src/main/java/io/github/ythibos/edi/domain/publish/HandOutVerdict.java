package io.github.ythibos.edi.domain.publish;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public record HandOutVerdict(List<TextFinding> findings) {

    public HandOutVerdict {
        findings = List.copyOf(findings);
    }

    public static HandOutVerdict of(List<HandOutFile> files, DenyList denyList, BuildMachine machine, List<TextFinding> secrets) {
        return new HandOutVerdict(Stream.concat(secrets.stream(), files.stream().flatMap(file -> findingsIn(file, denyList, machine))).toList());
    }

    public boolean allowsHandOut() {
        return findings.isEmpty();
    }

    public List<String> report() {
        return Stream.concat(findings.stream().map(TextFinding::toString), Stream.of(conclusion())).toList();
    }

    private static Stream<TextFinding> findingsIn(HandOutFile file, DenyList denyList, BuildMachine machine) {
        return IntStream.range(0, file.strings().size())
                .boxed()
                .flatMap(string -> findingsIn(file, string, denyList, machine));
    }

    private static Stream<TextFinding> findingsIn(HandOutFile file, int string, DenyList denyList, BuildMachine machine) {
        String text = file.strings().get(string);
        String place = file.placeOf(string);
        return Stream.of(
                        denyList.termsIn(text).map(term -> new TextFinding(PublishRule.DENIED_TERM, place, term.place())),
                        machine.namesIn(text).map(name -> new TextFinding(PublishRule.BUILD_MACHINE, place, "the building machine's " + name.what())),
                        file.part().isScannedForMachineTraces() ? MachineTraces.findingsIn(text, place) : Stream.<TextFinding>empty())
                .flatMap(findings -> findings);
    }

    private String conclusion() {
        return allowsHandOut()
                ? "Clear: no secret and no personal material in the build CI hands out."
                : "Refused: the build carries a secret, personal material or strings that were not scanned, so CI hands none of it out.";
    }
}
