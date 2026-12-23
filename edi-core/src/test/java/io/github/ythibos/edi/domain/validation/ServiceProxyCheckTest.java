package io.github.ythibos.edi.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Agreeing;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Differing;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Unmade;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.Installed;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.NotInstalled;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.Unreadable;

@Tag("domain")
class ServiceProxyCheckTest {

    private static final String PROXY = "http://proxy.example.org:3128";

    @Test
    void agreesWhenNoServiceIsInstalled() {
        assertThat(ServiceProxyCheck.of(new NotInstalled(), settings("HTTPS_PROXY", PROXY))).isEqualTo(new Agreeing());
    }

    @Test
    void agreesWhenEachProxyVariableHoldsTheSameValueOnBothSides() {
        ValidationServiceReading reading = new Installed("tool.service", settings("HTTPS_PROXY", PROXY, "NO_PROXY", "localhost"));

        assertThat(ServiceProxyCheck.of(reading, settings("HTTPS_PROXY", PROXY, "NO_PROXY", "localhost", "HOME", "/home/someone"))).isEqualTo(new Agreeing());
    }

    @Test
    void ignoresVariablesThatAreNoProxyVariablesAndBlankOnes() {
        ValidationServiceReading reading = new Installed("tool.service", settings("PATH", "/usr/bin", "HTTP_PROXY", " "));

        assertThat(ServiceProxyCheck.of(reading, ProxySettings.none())).isEqualTo(new Agreeing());
    }

    @Test
    void readsTheTwoCasesOfOneVariableAsTheSameVariable() {
        ValidationServiceReading reading = new Installed("tool.service", settings("https_proxy", PROXY));

        assertThat(ServiceProxyCheck.of(reading, settings("HTTPS_PROXY", PROXY))).isEqualTo(new Agreeing());
    }

    @Test
    void namesASpellingTheServiceHoldsWithAnotherValueBesideOneThatAgrees() {
        ValidationServiceReading reading = new Installed("tool.service", settings("HTTPS_PROXY", PROXY, "https_proxy", "http://old.example.org:80"));

        assertThat(differencesOf(ServiceProxyCheck.of(reading, settings("HTTPS_PROXY", PROXY))))
                .containsExactly(new ProxyDifference("https_proxy", "http://old.example.org:80", PROXY));
    }

    @Test
    void namesBothSpellingsTheServiceHoldsWhenNeitherAgrees() {
        ValidationServiceReading reading = new Installed("tool.service", settings("HTTPS_PROXY", PROXY, "https_proxy", PROXY));

        assertThat(differencesOf(ServiceProxyCheck.of(reading, ProxySettings.none())))
                .containsExactly(new ProxyDifference("HTTPS_PROXY", PROXY, null), new ProxyDifference("https_proxy", PROXY, null));
    }

    @Test
    void comparesEachSpellingWithTheSameSpellingOfTheMachine() {
        ProxySettings machine = settings("HTTPS_PROXY", PROXY, "https_proxy", "http://other.example.org:80");

        assertThat(ServiceProxyCheck.of(new Installed("tool.service", machine), machine)).isEqualTo(new Agreeing());
        assertThat(differencesOf(ServiceProxyCheck.of(new Installed("tool.service", settings("https_proxy", PROXY)), machine)))
                .containsExactly(new ProxyDifference("https_proxy", PROXY, "http://other.example.org:80"));
    }

    @Test
    void namesAVariableOnlyTheMachineSets() {
        assertThat(differencesOf(ServiceProxyCheck.of(new Installed("tool.service", ProxySettings.none()), settings("https_proxy", PROXY))))
                .containsExactly(new ProxyDifference("https_proxy", null, PROXY));
    }

    @Test
    void namesEachVariableThatDiffersWithTheValueOfBothSides() {
        ValidationServiceReading reading = new Installed("tool.service", settings("HTTP_PROXY", PROXY, "https_proxy", PROXY, "NO_PROXY", "localhost"));

        ServiceProxyCheck check = ServiceProxyCheck.of(reading, settings("HTTP_PROXY", PROXY, "HTTPS_PROXY", "http://other.example.org:80"));

        assertThat(check).isInstanceOfSatisfying(Differing.class, differing -> assertThat(differing.differences()).containsExactly(
                new ProxyDifference("https_proxy", PROXY, "http://other.example.org:80"), new ProxyDifference("NO_PROXY", "localhost", null)));
    }

    @Test
    void saysTheServiceTheDifferencesAndTheRepairInOneSentence() {
        Differing differing = new Differing("tool.service", List.of(new ProxyDifference("HTTPS_PROXY", PROXY, null)));

        assertThat(differing.sentence()).isEqualTo("The validation service tool.service runs with proxy settings other than this machine's:"
                + " HTTPS_PROXY is " + PROXY + " in the service and not set on this machine."
                + " Correct or remove the proxy Environment lines of the service definition, then run systemctl --user daemon-reload"
                + " and systemctl --user restart tool.service;"
                + " the repair is the captain's.");
    }

    @Test
    void keepsTheCredentialsOfAProxyAddressOutOfEveryMessage() {
        ProxyDifference difference = new ProxyDifference("HTTPS_PROXY", "http://jdoe:p@ss:word@proxy.example.org:3128", "jdoe:secret@proxy.example.org:3128");

        assertThat(difference.sentence()).isEqualTo("HTTPS_PROXY is http://***@proxy.example.org:3128 in the service and ***@proxy.example.org:3128"
                + " on this machine");
        assertThat(difference.toString()).doesNotContain("jdoe", "secret", "word");
    }

    @Test
    void saysThatTwoAddressesDifferInTheirCredentialsOnlyWithoutPrintingThem() {
        ProxyDifference difference = new ProxyDifference("HTTPS_PROXY", "http://jdoe:before@proxy.example.org:3128", "http://jdoe:after@proxy.example.org:3128");

        assertThat(difference.sentence()).isEqualTo("HTTPS_PROXY is http://***@proxy.example.org:3128 in the service and on this machine,"
                + " and the two addresses differ in their credentials only");
    }

    @Test
    void passesOnWhyTheServiceCouldNotBeRead() {
        assertThat(ServiceProxyCheck.of(new Unreadable("no systemd."), ProxySettings.none()).toString()).contains("no systemd.");
        assertThat(new Unmade("no systemd.").sentence()).isEqualTo("The proxy settings of the validation service could not be compared with this machine's:"
                + " no systemd.");
    }

    private static List<ProxyDifference> differencesOf(ServiceProxyCheck check) {
        assertThat(check).isInstanceOf(Differing.class);
        return ((Differing) check).differences();
    }

    private static ProxySettings settings(String... namesAndValues) {
        Map<String, String> variables = new HashMap<>();
        for (int at = 0; at < namesAndValues.length; at += 2) {
            variables.put(namesAndValues[at], namesAndValues[at + 1]);
        }
        return new ProxySettings(variables);
    }
}
