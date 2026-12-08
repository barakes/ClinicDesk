package io.github.barakes.clinicdesk.patients;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import io.github.barakes.clinicdesk.Errors;

class PhoneTest {

    @Test
    void aMobileTypedAnyUsualWayIsKeptTheSame() {
        for (String typed : new String[] {"0501234567", "050-1234567", "050 123 4567", "+972 50-123-4567",
                "972501234567", "(050) 123-4567"}) {
            assertEquals("972501234567", Phone.normalize(typed), typed);
        }
    }

    @Test
    void aLandlineToo() {
        assertEquals("97248123456", Phone.normalize("04-8123456"));
        assertEquals("97228123456", Phone.normalize("+972-2-812-3456"));
        assertEquals("972771234567", Phone.normalize("077-1234567"));
    }

    @Test
    void notAnIsraeliPhoneNumber() {
        for (String typed : new String[] {"", " ", "abc", "050123456", "05012345678", "+1 212 555 0100",
                "0101234567", "050-12a4567", "*0501234567",
                "0612345678", "05-1234567"}) {
            assertThrows(Errors.BadRequest.class, () -> Phone.normalize(typed), typed);
        }
        assertThrows(Errors.BadRequest.class, () -> Phone.normalize(null));
    }
}
