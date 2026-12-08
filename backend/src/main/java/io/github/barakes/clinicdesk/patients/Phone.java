package io.github.barakes.clinicdesk.patients;

import io.github.barakes.clinicdesk.Errors;

/**
 * Israeli phone numbers, kept in one form: digits only, starting with 972 (the country code), as a WhatsApp
 * link wants them (wa.me/972501234567). Typed any usual way: 050-1234567, 050 123 4567, +972 50-123-4567.
 */
public final class Phone {

    private Phone() {
    }

    public static String normalize(String typed) {
        if (typed == null || typed.isBlank()) {
            throw new Errors.BadRequest("A phone number is needed, for reminders");
        }
        String digits = typed.replaceAll("[\\s\\-().]", "");
        if (digits.startsWith("+")) {
            digits = digits.substring(1);
        }
        if (!digits.matches("\\d+")) {
            throw new Errors.BadRequest("A phone number has only digits (and maybe spaces, dashes or a +)");
        }
        if (digits.startsWith("0")) {
            digits = "972" + digits.substring(1);
        }
        // After 972: a mobile has 9 digits (5X XXX XXXX), so does a 07X number; a landline has 8
        // (02, 03, 04, 08 or 09 without its 0, then 7 digits).
        if (!digits.matches("972([57]\\d{8}|[23489]\\d{7})")) {
            throw new Errors.BadRequest("That isn't an Israeli phone number");
        }
        return digits;
    }
}
