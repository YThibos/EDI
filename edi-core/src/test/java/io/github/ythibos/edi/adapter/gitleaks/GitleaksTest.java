package io.github.ythibos.edi.adapter.gitleaks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.domain.publish.FindingPlace;
import io.github.ythibos.edi.domain.publish.HandOutFile;
import io.github.ythibos.edi.domain.publish.PublishFinding;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.publish.TextFinding;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.SyntheticSecrets;
import tools.jackson.databind.json.JsonMapper;

@Tag("adapter")
class GitleaksTest {

    private static final int FIRST_CHUNK_OF_A_FILE = 100_000;
    private static final int LONGEST_TEXT = 99_000;
    private static final int LOOK_AHEAD_FOR_A_BLANK_LINE = 25_000;
    private static final int FIRST_CUT = FIRST_CHUNK_OF_A_FILE + LOOK_AHEAD_FOR_A_BLANK_LINE;
    private static final String SETTING = "cloud.key=";
    private static final String SKIPPED_BY_GITLEAKS =
            "not scanned for secrets, since gitleaks skipped it, as it skips a binary file, an archive and any file in a directory on its allowlist";
    private static final String PUT_WHERE_AN_ISO_IMAGE_IS_SIGNED = "-".repeat(32_769 - ScannedText.OPENING.length()) + "CD001 ";
    private static final String FOUND_BY_GITLEAKS = "gitleaks rule aws-access-token";
    private static final String PROSE = "The change keeps every line of this description in plain prose.\n";
    private static final String TWO_BYTES_IN_UTF_8 = "é";
    private static final String WORDS = "the core keeps plain words ";
    private static final int END_OF_A_WORD_NEAR_THE_START = WORDS.indexOf(" keeps");
    private static final int LONGER_THAN_TWO_FILES = 210_000;
    private static final String FILLER = "the core keeps this string in plain words, 48 b.";
    private static final int STRINGS_FILLING_A_FILE = ScannedText.LONGEST / (FILLER.length() + StringBatch.BETWEEN_PIECES.length());

    private final Gitleaks gitleaks = new Gitleaks(new ExternalPrograms(), new JsonMapper());

    @TempDir
    private Path directory;

    @BeforeAll
    static void requireGitleaks() {
        assumeTrue(InstalledPrograms.answers("gitleaks", "version"), "gitleaks is not installed");
    }

    @Test
    void refusesADescriptionWhereGitleaksWouldCutASecret() {
        SecretAcrossTheFirstCut description = SecretAcrossTheFirstCut.of(SyntheticSecrets.awsAccessKeyId());

        assertThat(gitleaks.secretsIn(new RequestText("A long description", description.text())))
                .extracting(TextFinding::place)
                .contains(RequestText.placeOfWhole(RequestText.DESCRIPTION));
    }

    @Test
    void findsASecretInADescriptionOfTheBytesTheScanReadsWhole() {
        String secretLine = SETTING + SyntheticSecrets.awsAccessKeyId() + "\n";
        String prose = proseOf(LONGEST_TEXT - secretLine.length());

        assertThat(gitleaks.secretsIn(new RequestText("A description at the limit", prose + secretLine)))
                .extracting(TextFinding::place)
                .containsExactly(RequestText.placeOf(RequestText.DESCRIPTION, (int) prose.lines().count() + 1));
    }

    @Test
    void refusesADescriptionOneByteLongerThanTheScanReadsWhole() {
        assertThat(gitleaks.secretsIn(new RequestText("A description over the limit", proseOf(LONGEST_TEXT + 1))))
                .extracting(TextFinding::place)
                .containsExactly(RequestText.placeOfWhole(RequestText.DESCRIPTION));
    }

    @Test
    void measuresADescriptionInBytesNotCharacters() {
        String description = TWO_BYTES_IN_UTF_8.repeat(LONGEST_TEXT / 2 + 1);

        assertThat(gitleaks.secretsIn(new RequestText("A description in two-byte characters", description)))
                .extracting(TextFinding::place)
                .containsExactly(RequestText.placeOfWhole(RequestText.DESCRIPTION));
    }

    @Test
    void refusesATitleLongerThanTheScanReadsWhole() {
        assertThat(gitleaks.secretsIn(new RequestText("-".repeat(LONGEST_TEXT + 1), "A short description.")))
                .extracting(TextFinding::place)
                .containsExactly(RequestText.placeOfWhole(RequestText.TITLE));
    }

    @Test
    void findsASecretInAPushWhereGitleaksWouldCutAFileItReads() throws IOException {
        SecretAcrossTheFirstCut file = SecretAcrossTheFirstCut.of(SyntheticSecrets.awsAccessKeyId());
        FixtureRepository repository = FixtureRepository.initialise(directory)
                .write("README.md", "A project.\n")
                .commit("Start the project")
                .branch("notes")
                .write("docs/notes.md", file.text())
                .commit("Add the notes");

        assertThat(gitleaks.secretsIn(repository.root(), new RevisionRange("main..notes")))
                .extracting(PublishFinding::place)
                .containsExactly(new FindingPlace.Line("docs/notes.md", file.line()));
    }

    @ParameterizedTest
    @EnumSource(SkippedSignature.class)
    void findsASecretInATitleAndADescriptionThatOpenAsABinaryFileOrAnArchive(SkippedSignature signature) {
        String text = signature.opens("\n" + SETTING + SyntheticSecrets.awsAccessKeyId() + "\n");

        assertThat(gitleaks.secretsIn(new RequestText(text, text)))
                .extracting(TextFinding::place, TextFinding::reason)
                .containsExactlyInAnyOrder(
                        tuple(RequestText.placeOfWhole(RequestText.TITLE), FOUND_BY_GITLEAKS),
                        tuple(RequestText.placeOf(RequestText.DESCRIPTION, signature.lines() + 2), FOUND_BY_GITLEAKS));
    }

    @Test
    void refusesATitleAndADescriptionThatGitleaksSkipsAllTheSame() {
        String text = PUT_WHERE_AN_ISO_IMAGE_IS_SIGNED + SETTING + SyntheticSecrets.awsAccessKeyId();

        assertThat(gitleaks.secretsIn(new RequestText(text, text)))
                .extracting(TextFinding::place, TextFinding::reason)
                .containsExactly(
                        tuple(RequestText.placeOfWhole(RequestText.TITLE), SKIPPED_BY_GITLEAKS),
                        tuple(RequestText.placeOfWhole(RequestText.DESCRIPTION), SKIPPED_BY_GITLEAKS));
    }

    @Test
    void findsASecretOnALineOfADescriptionThatAsksGitleaksToAllowIt() {
        String description = "The setting is\n" + SETTING + SyntheticSecrets.awsAccessKeyId() + " # gitleaks:allow\n";

        assertThat(gitleaks.secretsIn(new RequestText("An allowed secret", description)))
                .extracting(TextFinding::place)
                .containsExactly(RequestText.placeOf(RequestText.DESCRIPTION, 2));
    }

    @Test
    void findsNothingInAnEmptyDescription() {
        assertThat(gitleaks.secretsIn(new RequestText("No description", ""))).isEmpty();
    }

    @Test
    void findsASecretInAPushOfTextFilesThatOpenAsABinaryFileOrAnArchive() throws IOException {
        List<SkippedSignature> signatures = SkippedSignature.inATextFileToGit().toList();

        assertThat(gitleaks.secretsIn(repositoryPushing(signatures), new RevisionRange("main..notes")))
                .extracting(PublishFinding::place)
                .containsExactlyInAnyOrderElementsOf(signatures.stream().map(GitleaksTest::placeOfItsSecret).toList());
    }

    @Test
    void readsNothingInAPushOfAFileThatIsBinaryToGit() throws IOException {
        List<SkippedSignature> signatures = SkippedSignature.inABinaryFileToGit().toList();

        assertThat(gitleaks.secretsIn(repositoryPushing(signatures), new RevisionRange("main..notes"))).isEmpty();
    }

    @Test
    void findsASecretInTheStringsOfABuildThatOpenAsABinaryFileOrAnArchive() {
        List<SkippedSignature> signatures = SkippedSignature.inAPrintableString().toList();
        List<HandOutFile> build = signatures.stream()
                .map(signature -> HandOutFile.read(signature.name(), binaryHolding(signature.opens(" " + SETTING + SyntheticSecrets.awsAccessKeyId()))))
                .toList();

        assertThat(gitleaks.secretsIn(build))
                .extracting(TextFinding::place, TextFinding::reason)
                .containsExactlyInAnyOrderElementsOf(signatures.stream()
                        .map(signature -> tuple("string 1 of " + signature, FOUND_BY_GITLEAKS))
                        .toList());
    }

    @Test
    void refusesTheStringsOfABuildThatGitleaksSkipsAllTheSame() {
        String skipped = PUT_WHERE_AN_ISO_IMAGE_IS_SIGNED + SETTING + SyntheticSecrets.awsAccessKeyId();
        List<HandOutFile> build = List.of(
                HandOutFile.read("edi", binaryHolding("edi 0.1.0")),
                HandOutFile.read("edi-core", binaryHolding(skipped)),
                HandOutFile.read("edi-speech", binaryHolding(skipped, "usage: edi-speech")));

        assertThat(gitleaks.secretsIn(build))
                .extracting(TextFinding::place, TextFinding::reason)
                .containsExactly(tuple("string 1 of edi-core", SKIPPED_BY_GITLEAKS), tuple("strings 1 to 2 of edi-speech", SKIPPED_BY_GITLEAKS));
    }

    @Test
    void findsASecretInTheStringsOfACompiledFileButLeavesTheUpstreamLibrariesToTheDenyList() {
        String secretLine = SETTING + SyntheticSecrets.awsAccessKeyId();
        List<HandOutFile> build = List.of(
                HandOutFile.read("edi-core", binaryHolding("edi 0.1.0", "the core", secretLine)),
                HandOutFile.read("lib/libonnxruntime.so", binaryHolding(secretLine)));

        assertThat(gitleaks.secretsIn(build))
                .extracting(TextFinding::place)
                .containsExactly("string 3 of edi-core");
    }

    @Test
    void findsASecretNearTheStartAcrossAPieceAndNearTheEndOfARunLongerThanGitleaksReadsWhole() {
        String secret = SETTING + SyntheticSecrets.awsAccessKeyId();
        String run = WORDS.repeat(LONGER_THAN_TWO_FILES / WORDS.length());
        List<HandOutFile> build = List.of(HandOutFile.read("edi-core", binaryHolding(
                "edi 0.1.0",
                secretAt(run, END_OF_A_WORD_NEAR_THE_START, secret),
                secretAt(run, StringBatch.LONGEST_PIECE - secret.length() / 2, secret),
                secretAt(run, run.length() - secret.length() - 10, secret))));

        assertThat(gitleaks.secretsIn(build))
                .extracting(TextFinding::place)
                .containsExactlyInAnyOrder("string 2 of edi-core", "string 3 of edi-core", "string 4 of edi-core");
    }

    @Test
    void findsASecretOverManyStringsAcrossTheEdgeOfAFileOfStrings() {
        List<String> strings = new ArrayList<>(Collections.nCopies(STRINGS_FILLING_A_FILE - 10, FILLER));
        strings.addAll(privateKeyLines());
        strings.addAll(Collections.nCopies(STRINGS_FILLING_A_FILE, FILLER));

        assertThat(gitleaks.secretsIn(List.of(HandOutFile.read("edi-core", binaryHolding(strings.toArray(String[]::new))))))
                .extracting(TextFinding::place)
                .containsExactly("string " + (STRINGS_FILLING_A_FILE - 9) + " of edi-core");
    }

    @Test
    void findsNoSecretWhereOneStringEndsInAKeywordAndTheNextLooksLikeAValue() {
        List<HandOutFile> build = List.of(HandOutFile.read("edi-core", binaryHolding(
                "SunTls12MasterSecret>", "SunTls12KeyMaterial", "SupportedKeyClasses:", "Signature.SHA3-384withRSA",
                "SupportedKeyFormats.>", "Alg.Alias.Cipher.OID.2.16.840.1.101.3.4.1.43")));

        assertThat(gitleaks.secretsIn(build)).isEmpty();
    }

    @Test
    void namesTheStringOfASecretFarBeyondTheBytesGitleaksReadsWhole() {
        String[] strings = IntStream.range(0, 6_000).mapToObj(string -> "the core keeps string " + string + " in plain words").toArray(String[]::new);
        strings[4_999] = SETTING + SyntheticSecrets.awsAccessKeyId();
        List<HandOutFile> build = List.of(
                HandOutFile.read("edi", binaryHolding("edi 0.1.0")),
                HandOutFile.read("edi-core", binaryHolding(strings)),
                HandOutFile.read("edi-speech", binaryHolding("usage: edi-speech", SETTING + SyntheticSecrets.awsAccessKeyId())));

        assertThat(gitleaks.secretsIn(build))
                .extracting(TextFinding::place)
                .containsExactlyInAnyOrder("string 5000 of edi-core", "string 2 of edi-speech");
    }

    private Path repositoryPushing(List<SkippedSignature> signatures) throws IOException {
        FixtureRepository repository = FixtureRepository.initialise(directory)
                .write("README.md", "A project.\n")
                .commit("Start the project")
                .branch("notes");
        for (SkippedSignature signature : signatures) {
            repository.write(fileOpeningAs(signature), signature.opens("\n" + SETTING + SyntheticSecrets.awsAccessKeyId() + "\n"));
        }
        return repository.commit("Add the notes").root();
    }

    private static FindingPlace placeOfItsSecret(SkippedSignature signature) {
        return new FindingPlace.Line(fileOpeningAs(signature), signature.lines() + 2);
    }

    private static String fileOpeningAs(SkippedSignature signature) {
        return "docs/" + signature + ".md";
    }

    private static String secretAt(String run, int offset, String secret) {
        return run.substring(0, offset) + secret + run.substring(offset);
    }

    private static List<String> privateKeyLines() {
        Random draw = new Random(494);
        List<String> lines = new ArrayList<>(List.of(armour("BEGIN")));
        for (int line = 0; line < 20; line++) {
            byte[] bytes = new byte[48];
            draw.nextBytes(bytes);
            lines.add(Base64.getEncoder().encodeToString(bytes));
        }
        lines.add(armour("END"));
        return lines;
    }

    private static String armour(String edge) {
        return "-----" + edge + " RSA PRIVATE" + " KEY-----";
    }

    private static byte[] binaryHolding(String... strings) {
        return ("\0\1" + String.join("\0\1", strings) + "\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static String proseOf(int bytes) {
        String whole = PROSE.repeat(bytes / PROSE.length() - 1);
        return whole + "-".repeat(bytes - whole.length() - 1) + "\n";
    }

    private record SecretAcrossTheFirstCut(String text, int line) {

        private static final int SECRET_BYTES_BEFORE_THE_CUT = 10;

        static SecretAcrossTheFirstCut of(String secret) {
            String prose = proseOf(FIRST_CUT - SECRET_BYTES_BEFORE_THE_CUT - SETTING.length());
            String text = prose + SETTING + secret + "\n" + PROSE.repeat(1000);
            return new SecretAcrossTheFirstCut(text, (int) prose.lines().count() + 1);
        }
    }
}
