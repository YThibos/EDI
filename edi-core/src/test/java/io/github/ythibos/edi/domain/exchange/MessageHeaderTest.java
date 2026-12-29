package io.github.ythibos.edi.domain.exchange;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class MessageHeaderTest {

    private static final MessageName NAME = new MessageName("20261222T193500Z-hall-lamp.md");
    private static final InstanceName DESKTOP = new InstanceName("desktop");
    private static final InstanceName LAPTOP = new InstanceName("laptop");

    @Test
    void readsTheSenderTimeAndReplyWishOfAMessageAddressedToThisInstance() {
        MessageHeader header = MessageHeader.of("""
                ---
                from: laptop
                to: desktop
                sent: 2026-12-22T19:36:10Z
                answers: -
                needs-reply: yes
                files: -
                ---
                The lamp is fitted.
                """);

        assertThat(header.isAddressedTo(DESKTOP)).isTrue();
        assertThat(header.message(NAME, LAPTOP)).isEqualTo(new ExchangeMessage(NAME, LAPTOP, Instant.parse("2026-12-22T19:36:10Z"), true, true));
    }

    @Test
    void takesTheTimeInTheFileNameWhenTheHeaderGivesNoReadableTime() {
        MessageHeader header = MessageHeader.of("---\nto: desktop\nsent: yesterday evening\n---\nThe lamp is fitted.\n");

        assertThat(header.message(NAME, LAPTOP).sent()).isEqualTo(Instant.parse("2026-12-22T19:35:00Z"));
        assertThat(header.message(NAME, LAPTOP).wantsAReply()).isFalse();
    }

    @Test
    void addressesNoInstanceWithoutAHeader() {
        assertThat(MessageHeader.of("to: desktop\nThe lamp is fitted.\n").isAddressedTo(DESKTOP)).isFalse();
        assertThat(MessageHeader.of("").isAddressedTo(DESKTOP)).isFalse();
    }

    @Test
    void readsNoFieldFromTheTextBelowTheHeader() {
        MessageHeader header = MessageHeader.of("---\nto: laptop\n---\nto: desktop\n");

        assertThat(header.isAddressedTo(DESKTOP)).isFalse();
        assertThat(header.isAddressedTo(LAPTOP)).isTrue();
    }
}
