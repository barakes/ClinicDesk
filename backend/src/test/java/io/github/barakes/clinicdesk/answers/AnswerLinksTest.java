package io.github.barakes.clinicdesk.answers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class AnswerLinksTest {

    private final AnswerLinks links = new AnswerLinks("a-test-secret-that-is-long-enough-0123456789");

    @Test
    void aLinkLeadsToItsOwnSession() {
        String token = links.tokenFor(42L);
        assertEquals(42L, links.appointmentOf(token));
        // 128 bits of signature: 22 characters after the number.
        assertEquals("42.".length() + 22, token.length());
    }

    @Test
    void aLinkCantBeChangedIntoAnotherSessions() {
        String token = links.tokenFor(42L);
        String signature = token.substring(token.indexOf('.') + 1);
        assertNull(links.appointmentOf("43." + signature));
        assertNull(links.appointmentOf("42." + signature.substring(1) + "A"));
        assertNull(links.appointmentOf("42"));
        assertNull(links.appointmentOf("x." + signature));
        assertNull(links.appointmentOf("-42." + signature));
        assertNull(links.appointmentOf("42.!!!"));
        assertNull(links.appointmentOf(null));
    }

    @Test
    void anotherSecretMakesOtherLinks() {
        AnswerLinks other = new AnswerLinks("another-secret-that-is-long-enough-012345678");
        assertNotEquals(links.tokenFor(42L), other.tokenFor(42L));
        assertNull(other.appointmentOf(links.tokenFor(42L)));
    }
}
