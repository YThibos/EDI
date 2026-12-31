package io.github.ythibos.edi.adapter.gitleaks;

import static org.assertj.core.api.Assertions.assertThat;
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
    private static final int LOOK_AHEAD_FOR_A_BLANK_LINE = 25_000;
    private static final int FIRST_CUT = FIRST_CHUNK_OF_A_FILE + LOOK_AHEAD_FOR_A_BLANK_LINE;
    private static final String SETTING = "cloud.key=";
    private static final String PROSE = "The change keeps every line of this description in plain prose.\n";
    private static final String TWO_BYTES_IN_UTF_8 = "é";
    private static final String WORDS = "the core keeps plain words ";
    private static final int END_OF_A_WORD_NEAR_THE_START = WORDS.indexOf(" keeps");
    private static final int LONGER_THAN_TWO_FILES = 210_000;
    private static final String FILLER = "the core keeps this string in plain words, 48 b.";
    private static final int STRINGS_FILLING_A_FILE = Gitleaks.BYTES_READ_WHOLE / (FILLER.length() + StringBatch.BETWEEN_PIECES.length());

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
    void findsASecretInADescriptionOfTheBytesGitleaksReadsWhole() {
        String secretLine = SETTING + SyntheticSecrets.awsAccessKeyId() + "\n";
        String prose = proseOf(FIRST_CHUNK_OF_A_FILE - secretLine.length());

        assertThat(gitleaks.secretsIn(new RequestText("A description at the limit", prose + secretLine)))
                .extracting(TextFinding::place)
                .containsExactly(RequestText.placeOf(RequestText.DESCRIPTION, (int) prose.lines().count() + 1));
    }

    @Test
    void refusesADescriptionOneByteLongerThanGitleaksReadsWhole() {
        assertThat(gitleaks.secretsIn(new RequestText("A description over the limit", proseOf(FIRST_CHUNK_OF_A_FILE + 1))))
                .extracting(TextFinding::place)
                .containsExactly(RequestText.placeOfWhole(RequestText.DESCRIPTION));
    }

    @Test
    void measuresADescriptionInBytesNotCharacters() {
        String description = TWO_BYTES_IN_UTF_8.repeat(FIRST_CHUNK_OF_A_FILE / 2 + 1);

        assertThat(gitleaks.secretsIn(new RequestText("A description in two-byte characters", description)))
                .extracting(TextFinding::place)
                .containsExactly(RequestText.placeOfWhole(RequestText.DESCRIPTION));
    }

    @Test
    void refusesATitleLongerThanGitleaksReadsWhole() {
        assertThat(gitleaks.secretsIn(new RequestText("-".repeat(FIRST_CHUNK_OF_A_FILE + 1), "A short description.")))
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
