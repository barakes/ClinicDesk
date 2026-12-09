package io.github.barakes.clinicdesk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import io.github.barakes.clinicdesk.accounts.AuthTokenRepository;
import io.github.barakes.clinicdesk.appointments.AppointmentRepository;
import io.github.barakes.clinicdesk.accounts.TherapistRepository;
import io.github.barakes.clinicdesk.patients.PatientRepository;

/** The whole API through real HTTP requests, against a real (temporary) PostgreSQL. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ApiTest {

    private static final AtomicInteger NEXT = new AtomicInteger(1);
    private static final Pattern TOKEN = Pattern.compile("\"token\":\"([^\"]+)\"");
    private static final Pattern ID = Pattern.compile("\"id\":(\\d+)");

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private TherapistRepository therapists;
    @Autowired
    private AuthTokenRepository tokens;
    @Autowired
    private PatientRepository patients;
    @Autowired
    private AppointmentRepository appointments;

    private MockMvc mvc;
    private String address;

    @BeforeEach
    void setUp() {
        therapists.deleteAll(); // and, through the database, everything under them
        // UTF-8, so Hebrew names come back as they went in.
        mvc = MockMvcBuilders.webAppContextSetup(context).defaultResponseCharacterEncoding(StandardCharsets.UTF_8).build();
        // Each test from its own address, so the limits of one test don't reach the next.
        address = "203.0.113." + NEXT.getAndIncrement();
    }

    // --- helpers ---

    private MockHttpServletRequestBuilder from(MockHttpServletRequestBuilder request) {
        return request.header("CF-Connecting-IP", address);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return from(request).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return from(request).header("Authorization", "Bearer " + token);
    }

    private static String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private static String patient(String name, String phone, Integer price) {
        return "{\"name\":\"" + name + "\",\"phone\":\"" + phone + "\",\"sessionPrice\":" + price + "}";
    }

    private static String find(Pattern pattern, String body) {
        Matcher m = pattern.matcher(body);
        assertTrue(m.find(), "not in: " + body);
        return m.group(1);
    }

    private String signUp(String email) throws Exception {
        String body = mvc.perform(json(post("/api/therapists"), credentials(email, "a-good-password")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return find(TOKEN, body);
    }

    private String addPatient(String token, String name) throws Exception {
        String body = mvc.perform(json(as(token, post("/api/patients")), patient(name, "050-1234567", 350)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return find(ID, body);
    }

    // --- accounts ---

    @Test
    void signUpSignsIn() throws Exception {
        String token = signUp("Dana@Example.com ");
        mvc.perform(as(token, get("/api/me")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("dana@example.com"));
    }

    @Test
    void withoutAValidTokenThereIsNoWayIn() throws Exception {
        mvc.perform(from(get("/api/me"))).andExpect(status().isUnauthorized());
        mvc.perform(as("not-a-real-token", get("/api/patients"))).andExpect(status().isUnauthorized());
        mvc.perform(from(get("/api/patients")).header("Authorization", "Basic abc")).andExpect(status().isUnauthorized());
    }

    @Test
    void onlyTheHashOfATokenIsKept() throws Exception {
        String token = signUp("dana@example.com");
        assertEquals(1, tokens.count());
        assertTrue(tokens.existsById(sha256(token)));
        assertTrue(tokens.findById(token).isEmpty());
    }

    private static String sha256(String text) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void signInRightAndWrong() throws Exception {
        signUp("dana@example.com");
        String body = mvc.perform(json(post("/api/sessions"), credentials("DANA@example.com", "a-good-password")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        mvc.perform(as(find(TOKEN, body), get("/api/me"))).andExpect(status().isOk());

        // A wrong password and an email with no account get the very same answer.
        String wrongPassword = mvc.perform(json(post("/api/sessions"), credentials("dana@example.com", "not-the-password")))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String noAccount = mvc.perform(json(post("/api/sessions"), credentials("nobody@example.com", "a-good-password")))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertEquals(wrongPassword, noAccount);
    }

    @Test
    void oneAccountPerEmail() throws Exception {
        signUp("dana@example.com");
        mvc.perform(json(post("/api/therapists"), credentials("Dana@Example.com", "another-password")))
                .andExpect(status().isConflict());
    }

    @Test
    void emailsAndPasswordsThatAreRefused() throws Exception {
        mvc.perform(json(post("/api/therapists"), credentials("not-an-email", "a-good-password"))).andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/therapists"), credentials("dana@example.com", "short"))).andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/therapists"), credentials("dana@example.com", "x".repeat(73)))).andExpect(status().isBadRequest());
        assertEquals(0, therapists.count());
    }

    @Test
    void signingOutEndsTheToken() throws Exception {
        String token = signUp("dana@example.com");
        mvc.perform(as(token, delete("/api/sessions"))).andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/me"))).andExpect(status().isUnauthorized());
    }

    @Test
    void tooManyWrongSignInsAreStopped() throws Exception {
        signUp("dana@example.com");
        for (int i = 0; i < 10; i++) {
            mvc.perform(json(post("/api/sessions"), credentials("dana@example.com", "wrong-" + i))).andExpect(status().isUnauthorized());
        }
        // Even the right password waits now.
        mvc.perform(json(post("/api/sessions"), credentials("dana@example.com", "a-good-password")))
                .andExpect(status().isTooManyRequests());
    }

    // --- patients ---

    @Test
    void aTherapistAddsChangesAndDeletesPatients() throws Exception {
        String token = signUp("dana@example.com");
        mvc.perform(json(as(token, post("/api/patients")), patient("  יוסי   כהן ", "+972 52-765-4321", null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("יוסי כהן"))
                .andExpect(jsonPath("$.phone").value("972527654321"))
                .andExpect(jsonPath("$.sessionPrice").isEmpty());
        String id = addPatient(token, "אבי לוי");

        // By name.
        mvc.perform(as(token, get("/api/patients")))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("אבי לוי"))
                .andExpect(jsonPath("$[0].sessionPrice").value(350))
                .andExpect(jsonPath("$[1].name").value("יוסי כהן"));

        mvc.perform(json(as(token, put("/api/patients/" + id)), patient("אבי לוי", "04-8123456", 400)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("97248123456"))
                .andExpect(jsonPath("$.sessionPrice").value(400));

        mvc.perform(as(token, delete("/api/patients/" + id))).andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/patients"))).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void aTherapistSeesOnlyTheirOwnPatients() throws Exception {
        String dana = signUp("dana@example.com");
        String yossi = signUp("yossi@example.com");
        String danasPatient = addPatient(dana, "נועה");
        addPatient(yossi, "איתי");

        mvc.perform(as(dana, get("/api/patients")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("נועה"));

        // Another therapist's patient: the same 404 as one that doesn't exist.
        mvc.perform(json(as(yossi, put("/api/patients/" + danasPatient)), patient("x", "0501234567", null)))
                .andExpect(status().isNotFound());
        mvc.perform(as(yossi, delete("/api/patients/" + danasPatient))).andExpect(status().isNotFound());
        mvc.perform(as(yossi, delete("/api/patients/999999"))).andExpect(status().isNotFound());
        assertEquals(2, patients.count());
    }

    @Test
    void patientsThatAreRefused() throws Exception {
        String token = signUp("dana@example.com");
        for (String body : new String[] {
                patient(" ", "0501234567", null),
                patient("א".repeat(61), "0501234567", null),
                patient("נועה", "123", null),
                patient("נועה", "", null),
                patient("נועה", "0501234567", -1),
                patient("נועה", "0501234567", 10001)}) {
            mvc.perform(json(as(token, post("/api/patients")), body)).andExpect(status().isBadRequest());
        }
        assertEquals(0, patients.count());
    }

    @Test
    void deletingTheAccountDeletesItsPatientsAndSignIns() throws Exception {
        String token = signUp("dana@example.com");
        addPatient(token, "נועה");
        mvc.perform(as(token, delete("/api/me"))).andExpect(status().isNoContent());
        assertEquals(0, therapists.count());
        assertEquals(0, patients.count());
        assertEquals(0, tokens.count());
    }

    // --- the calendar ---

    private static String booking(String patientId, String startsAt, int minutes, int weeks) {
        return "{\"patientId\":" + patientId + ",\"startsAt\":\"" + startsAt + "\",\"minutes\":" + minutes
                + ",\"weeks\":" + weeks + "}";
    }

    private String book(String token, String patientId, String startsAt, int minutes) throws Exception {
        String body = mvc.perform(json(as(token, post("/api/appointments")), booking(patientId, startsAt, minutes, 1)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return find(ID, body);
    }

    /** Sunday to Sunday, midnight in Israel. */
    private static final String WEEK = "/api/appointments?from=2026-12-12T22:00:00Z&to=2026-12-19T22:00:00Z";

    @Test
    void aSessionIsBookedAndShownInItsWeek() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        mvc.perform(json(as(token, post("/api/appointments")), booking(noa, "2026-12-14T10:00:00+02:00", 50, 1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].patientName").value("נועה"))
                .andExpect(jsonPath("$[0].startsAt").value("2026-12-14T08:00:00Z"))
                .andExpect(jsonPath("$[0].endsAt").value("2026-12-14T08:50:00Z"))
                .andExpect(jsonPath("$[0].weekly").value(false));
        book(token, noa, "2026-12-13T09:00:00+02:00", 50);
        book(token, noa, "2026-12-21T09:00:00+02:00", 50); // the next week

        // By time, only this week.
        mvc.perform(as(token, get(WEEK)))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].startsAt").value("2026-12-13T07:00:00Z"))
                .andExpect(jsonPath("$[1].startsAt").value("2026-12-14T08:00:00Z"));
    }

    @Test
    void everyWeekKeepsTheClockTimeAcrossSummerTime() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        // Israel moves to summer time on Friday, March 26, 2027: 10:00 stays 10:00 on the clock.
        mvc.perform(json(as(token, post("/api/appointments")), booking(noa, "2027-03-21T10:00:00+02:00", 50, 3)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].startsAt").value("2027-03-21T08:00:00Z"))
                .andExpect(jsonPath("$[1].startsAt").value("2027-03-28T07:00:00Z"))
                .andExpect(jsonPath("$[2].startsAt").value("2027-04-04T07:00:00Z"))
                .andExpect(jsonPath("$[0].weekly").value(true));
    }

    @Test
    void twoSessionsNeverOverlap() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        String avi = addPatient(token, "אבי");
        book(token, noa, "2026-12-14T10:00:00+02:00", 50);

        mvc.perform(json(as(token, post("/api/appointments")), booking(avi, "2026-12-14T10:30:00+02:00", 50, 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.taken[0]").value("2026-12-14T08:30:00Z"));
        // Right after it is fine.
        book(token, avi, "2026-12-14T10:50:00+02:00", 50);

        // Every week, with one week taken: nothing is booked, and the answer says which week.
        book(token, noa, "2026-12-28T12:00:00+02:00", 50);
        mvc.perform(json(as(token, post("/api/appointments")), booking(avi, "2026-12-14T12:00:00+02:00", 50, 4)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.taken.length()").value(1))
                .andExpect(jsonPath("$.taken[0]").value("2026-12-28T10:00:00Z"));
        assertEquals(3, appointments.count());
    }

    @Test
    void theDatabaseItselfRefusesAnOverlap() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        book(token, noa, "2026-12-14T10:00:00+02:00", 50);
        var first = appointments.findAll().getFirst();
        // Straight to the database, past the service's own check: the exclusion constraint still says no.
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> appointments.saveAndFlush(new io.github.barakes.clinicdesk.appointments.Appointment(
                        first.getTherapistId(), first.getPatientId(), first.getStartsAt().plusSeconds(600),
                        first.getEndsAt().plusSeconds(600), null, first.getStartsAt())));
    }

    @Test
    void aSessionMovesOnlyToAFreeTime() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        String a = book(token, noa, "2026-12-14T10:00:00+02:00", 50);
        book(token, noa, "2026-12-14T12:00:00+02:00", 50);

        mvc.perform(json(as(token, put("/api/appointments/" + a)), "{\"startsAt\":\"2026-12-14T11:30:00+02:00\",\"minutes\":50}"))
                .andExpect(status().isConflict());
        // A little later than itself: it doesn't clash with itself.
        mvc.perform(json(as(token, put("/api/appointments/" + a)), "{\"startsAt\":\"2026-12-14T10:15:00+02:00\",\"minutes\":60}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startsAt").value("2026-12-14T08:15:00Z"))
                .andExpect(jsonPath("$.endsAt").value("2026-12-14T09:15:00Z"));
    }

    @Test
    void cancellingOneOrTheRestOfTheWeeks() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        String body = mvc.perform(json(as(token, post("/api/appointments")), booking(noa, "2026-12-13T10:00:00+02:00", 50, 4)))
                .andReturn().getResponse().getContentAsString();
        Matcher ids = ID.matcher(body);
        String[] week = new String[4];
        for (int i = 0; i < 4; i++) {
            assertTrue(ids.find());
            week[i] = ids.group(1);
        }
        mvc.perform(as(token, delete("/api/appointments/" + week[0]))).andExpect(jsonPath("$.cancelled").value(1));
        mvc.perform(as(token, delete("/api/appointments/" + week[2] + "?andFollowing=true"))).andExpect(jsonPath("$.cancelled").value(2));
        mvc.perform(as(token, get("/api/appointments?from=2026-12-01T00:00:00Z&to=2027-01-31T00:00:00Z")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(Long.parseLong(week[1])));
        // A cancelled session is gone from the calendar, and its time is free again.
        mvc.perform(as(token, delete("/api/appointments/" + week[0]))).andExpect(status().isNotFound());
        book(token, noa, "2026-12-13T10:00:00+02:00", 50);
    }

    @Test
    void aTherapistTouchesOnlyTheirOwnCalendar() throws Exception {
        String dana = signUp("dana@example.com");
        String yossi = signUp("yossi@example.com");
        String danasPatient = addPatient(dana, "נועה");
        String danasSession = book(dana, danasPatient, "2026-12-14T10:00:00+02:00", 50);

        mvc.perform(json(as(yossi, post("/api/appointments")), booking(danasPatient, "2026-12-15T10:00:00+02:00", 50, 1)))
                .andExpect(status().isNotFound());
        mvc.perform(json(as(yossi, put("/api/appointments/" + danasSession)), "{\"startsAt\":\"2026-12-15T10:00:00+02:00\",\"minutes\":50}"))
                .andExpect(status().isNotFound());
        mvc.perform(as(yossi, delete("/api/appointments/" + danasSession))).andExpect(status().isNotFound());
        mvc.perform(as(yossi, get(WEEK))).andExpect(jsonPath("$.length()").value(0));
        // Their calendars are separate: the same time is free for another therapist.
        book(yossi, addPatient(yossi, "איתי"), "2026-12-14T10:00:00+02:00", 50);
    }

    @Test
    void sessionsThatAreRefused() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        for (String body : new String[] {
                booking(noa, "2026-12-14T10:00:00+02:00", 5, 1),
                booking(noa, "2026-12-14T10:00:00+02:00", 245, 1),
                booking(noa, "2026-12-14T10:00:00+02:00", 52, 1),
                booking(noa, "2026-12-14T10:03:00+02:00", 50, 1),
                booking(noa, "2026-12-14T10:00:00+02:00", 50, 0),
                booking(noa, "2026-12-14T10:00:00+02:00", 50, 53),
                "{\"patientId\":" + noa + ",\"minutes\":50}"}) {
            mvc.perform(json(as(token, post("/api/appointments")), body)).andExpect(status().isBadRequest());
        }
        mvc.perform(as(token, get("/api/appointments?from=2026-01-01T00:00:00Z&to=2026-06-01T00:00:00Z")))
                .andExpect(status().isBadRequest());
        assertEquals(0, appointments.count());
    }

    @Test
    void deletingAPatientDeletesTheirSessions() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        book(token, noa, "2026-12-14T10:00:00+02:00", 50);
        mvc.perform(as(token, delete("/api/patients/" + noa))).andExpect(status().isNoContent());
        assertEquals(0, appointments.count());
    }

    // --- reminders ---

    @Test
    void theDaysRemindersWithPhonesAndWhoWasReminded() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה לוי");
        String a = book(token, noa, "2026-12-14T23:30:00+02:00", 20); // late on Monday, Israel time
        String b = book(token, noa, "2026-12-14T09:00:00+02:00", 50);
        book(token, noa, "2026-12-15T00:00:00+02:00", 50); // already Tuesday

        mvc.perform(as(token, get("/api/reminders?day=2026-12-14")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("היי {שם}, תזכורת לפגישה שלנו {יום}, {תאריך} בשעה {שעה}. לאישור הגעה או ביטול: {קישור}"))
                .andExpect(jsonPath("$.sessions.length()").value(2))
                .andExpect(jsonPath("$.sessions[0].id").value(Long.parseLong(b)))
                .andExpect(jsonPath("$.sessions[0].patientName").value("נועה לוי"))
                .andExpect(jsonPath("$.sessions[0].phone").value("972501234567"))
                .andExpect(jsonPath("$.sessions[0].remindedAt").isEmpty());

        mvc.perform(as(token, post("/api/appointments/" + a + "/reminded")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remindedAt").isNotEmpty());
        mvc.perform(as(token, get("/api/reminders?day=2026-12-14")))
                .andExpect(jsonPath("$.sessions[1].remindedAt").isNotEmpty());

        // Sent by mistake: undone.
        mvc.perform(as(token, delete("/api/appointments/" + a + "/reminded"))).andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/reminders?day=2026-12-14")))
                .andExpect(jsonPath("$.sessions[1].remindedAt").isEmpty());
    }

    @Test
    void movingASessionMeansItsReminderIsDueAgain() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        String a = book(token, noa, "2026-12-14T10:00:00+02:00", 50);
        mvc.perform(as(token, post("/api/appointments/" + a + "/reminded"))).andExpect(status().isOk());
        // Only longer: still the same time, the reminder still holds.
        mvc.perform(json(as(token, put("/api/appointments/" + a)), "{\"startsAt\":\"2026-12-14T10:00:00+02:00\",\"minutes\":60}"));
        mvc.perform(as(token, get("/api/reminders?day=2026-12-14"))).andExpect(jsonPath("$.sessions[0].remindedAt").isNotEmpty());
        mvc.perform(json(as(token, put("/api/appointments/" + a)), "{\"startsAt\":\"2026-12-14T11:00:00+02:00\",\"minutes\":60}"));
        mvc.perform(as(token, get("/api/reminders?day=2026-12-14"))).andExpect(jsonPath("$.sessions[0].remindedAt").isEmpty());
    }

    @Test
    void theTherapistsOwnWording() throws Exception {
        String token = signUp("dana@example.com");
        mvc.perform(json(as(token, put("/api/reminders/text")), "{\"text\":\"  שלום {שם}, מחכה לך מחר ב־{שעה}  \"}"))
                .andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/reminders?day=2026-12-14")))
                .andExpect(jsonPath("$.text").value("שלום {שם}, מחכה לך מחר ב־{שעה}"));
        mvc.perform(json(as(token, put("/api/reminders/text")), "{\"text\":\"" + "א".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest());
        // Blank: back to the default.
        mvc.perform(json(as(token, put("/api/reminders/text")), "{\"text\":\" \"}")).andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/reminders?day=2026-12-14")))
                .andExpect(jsonPath("$.text").value("היי {שם}, תזכורת לפגישה שלנו {יום}, {תאריך} בשעה {שעה}. לאישור הגעה או ביטול: {קישור}"));
    }

    @Test
    void remindersAreOnlyForTheTherapistsOwnSessions() throws Exception {
        String dana = signUp("dana@example.com");
        String yossi = signUp("yossi@example.com");
        String session = book(dana, addPatient(dana, "נועה"), "2026-12-14T10:00:00+02:00", 50);
        mvc.perform(as(yossi, get("/api/reminders?day=2026-12-14"))).andExpect(jsonPath("$.sessions.length()").value(0));
        mvc.perform(as(yossi, post("/api/appointments/" + session + "/reminded"))).andExpect(status().isNotFound());
        mvc.perform(as(yossi, delete("/api/appointments/" + session + "/reminded"))).andExpect(status().isNotFound());
        mvc.perform(as(dana, get("/api/reminders?day=not-a-day"))).andExpect(status().isBadRequest());
    }

    // --- the patient's answer, through the link in the reminder ---

    private static final Pattern ANSWER_TOKEN = Pattern.compile("\"answerToken\":\"([^\"]+)\"");

    private String answerLink(String token, String day) throws Exception {
        String body = mvc.perform(as(token, get("/api/reminders?day=" + day))).andReturn().getResponse().getContentAsString();
        return find(ANSWER_TOKEN, body);
    }

    @Test
    void thePatientAnswersThroughTheLinkWithoutSigningIn() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה לוי");
        book(token, noa, "2026-12-14T10:00:00+02:00", 50);
        String link = answerLink(token, "2026-12-14");

        // Only the time: no name, no phone.
        String seen = mvc.perform(from(get("/api/answers/" + link)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startsAt").value("2026-12-14T08:00:00Z"))
                .andExpect(jsonPath("$.status").value("booked"))
                .andExpect(jsonPath("$.open").value(true))
                .andExpect(jsonPath("$.response").isEmpty())
                .andReturn().getResponse().getContentAsString();
        assertTrue(!seen.contains("נועה") && !seen.contains("972"), seen);

        mvc.perform(json(post("/api/answers/" + link), "{\"response\":\"cancel\"}")).andExpect(status().isNoContent());
        // The therapist sees it, in the calendar and with the reminders; the session itself isn't cancelled.
        mvc.perform(as(token, get(WEEK)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].response").value("cancel"));
        // A change of mind, before the session.
        mvc.perform(json(post("/api/answers/" + link), "{\"response\":\"coming\"}")).andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/reminders?day=2026-12-14"))).andExpect(jsonPath("$.sessions[0].response").value("coming"));

        mvc.perform(json(post("/api/answers/" + link), "{\"response\":\"maybe\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void aMovedSessionAsksAgain() throws Exception {
        String token = signUp("dana@example.com");
        String a = book(token, addPatient(token, "נועה"), "2026-12-14T10:00:00+02:00", 50);
        String link = answerLink(token, "2026-12-14");
        mvc.perform(json(post("/api/answers/" + link), "{\"response\":\"coming\"}")).andExpect(status().isNoContent());
        mvc.perform(json(as(token, put("/api/appointments/" + a)), "{\"startsAt\":\"2026-12-14T12:00:00+02:00\",\"minutes\":50}"));
        mvc.perform(from(get("/api/answers/" + link))).andExpect(jsonPath("$.response").isEmpty());
    }

    @Test
    void aCancelledOrStartedSessionTakesNoAnswer() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        String a = book(token, noa, "2026-12-14T10:00:00+02:00", 50);
        String link = answerLink(token, "2026-12-14");
        mvc.perform(as(token, delete("/api/appointments/" + a)));
        mvc.perform(from(get("/api/answers/" + link)))
                .andExpect(jsonPath("$.status").value("cancelled"))
                .andExpect(jsonPath("$.open").value(false));
        mvc.perform(json(post("/api/answers/" + link), "{\"response\":\"coming\"}")).andExpect(status().isGone());

        // Started a few minutes ago (Israel time, on a 5-minute mark): too late to answer.
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Jerusalem"));
        java.time.ZonedDateTime started = now.withSecond(0).withNano(0).minusMinutes(now.getMinute() % 5 + 5);
        // As an instant ("...T06:45:00Z"): a zoned time's toString() drops ":00" seconds, which isn't a valid instant.
        book(token, noa, started.toInstant().toString(), 60);
        String startedLink = answerLink(token, started.toLocalDate().toString());
        mvc.perform(from(get("/api/answers/" + startedLink))).andExpect(jsonPath("$.open").value(false));
        mvc.perform(json(post("/api/answers/" + startedLink), "{\"response\":\"cancel\"}")).andExpect(status().isGone());

        // Long over: the link shows nothing.
        book(token, noa, "2026-01-05T10:00:00+02:00", 50);
        mvc.perform(from(get("/api/answers/" + answerLink(token, "2026-01-05")))).andExpect(status().isGone());
    }

    @Test
    void aWrongLinkIsA404AndGuessingIsStopped() throws Exception {
        String token = signUp("dana@example.com");
        book(token, addPatient(token, "נועה"), "2026-12-14T10:00:00+02:00", 50);
        String link = answerLink(token, "2026-12-14");
        String forged = (Long.parseLong(link.substring(0, link.indexOf('.'))) + 1) + link.substring(link.indexOf('.'));
        for (int i = 0; i < 20; i++) {
            mvc.perform(from(get("/api/answers/" + forged))).andExpect(status().isNotFound());
        }
        // Even the right link waits now, from that address.
        mvc.perform(from(get("/api/answers/" + link))).andExpect(status().isTooManyRequests());
    }

    // --- payments ---

    private static final String THIS_MONTH = java.time.YearMonth.now(java.time.ZoneId.of("Asia/Jerusalem")).toString();

    private String addUnpricedPatient(String token, String name) throws Exception {
        String body = mvc.perform(json(as(token, post("/api/patients")), patient(name, "052-7654321", null)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return find(ID, body);
    }

    private void pay(String token, String session, String body) throws Exception {
        mvc.perform(json(as(token, post("/api/appointments/" + session + "/payment")), body)).andExpect(status().isNoContent());
    }

    @Test
    void whoStillOwesAndHowMuch() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה"); // 350 a session
        String avi = addUnpricedPatient(token, "אבי");
        book(token, noa, "2026-11-02T10:00:00+02:00", 50);
        book(token, noa, "2026-11-09T10:00:00+02:00", 50);
        book(token, avi, "2026-11-03T10:00:00+02:00", 50);
        String cancelled = book(token, noa, "2026-11-16T10:00:00+02:00", 50);
        mvc.perform(as(token, delete("/api/appointments/" + cancelled)));
        book(token, noa, "2027-02-01T10:00:00+02:00", 50); // not yet: owes nothing for it

        mvc.perform(as(token, get("/api/payments?month=" + THIS_MONTH)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owedTotal").value(700))
                .andExpect(jsonPath("$.owing.length()").value(2))
                .andExpect(jsonPath("$.owing[0].name").value("נועה"))
                .andExpect(jsonPath("$.owing[0].total").value(700))
                .andExpect(jsonPath("$.owing[0].sessions.length()").value(2))
                .andExpect(jsonPath("$.owing[0].phone").value("972501234567"))
                // A patient with no price: owed, with the price unknown.
                .andExpect(jsonPath("$.owing[1].name").value("אבי"))
                .andExpect(jsonPath("$.owing[1].total").value(0))
                .andExpect(jsonPath("$.owing[1].unpriced").value(1))
                .andExpect(jsonPath("$.month.total").value(0));
    }

    @Test
    void aSessionIsPaidOnceAndKeepsWhatWasPaid() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        String first = book(token, noa, "2026-11-02T10:00:00+02:00", 50);
        String second = book(token, noa, "2026-11-09T10:00:00+02:00", 50);

        pay(token, first, "{\"method\":\"bit\"}");
        pay(token, second, "{\"method\":\"cash\",\"price\":300}"); // a different price, this time
        mvc.perform(json(as(token, post("/api/appointments/" + first + "/payment")), "{\"method\":\"cash\"}"))
                .andExpect(status().isConflict());

        // The patient's price goes up later: what was paid stays as it was.
        mvc.perform(json(as(token, put("/api/patients/" + noa)), patient("נועה", "050-1234567", 400)));
        mvc.perform(as(token, get("/api/payments?month=" + THIS_MONTH)))
                .andExpect(jsonPath("$.owing.length()").value(0))
                .andExpect(jsonPath("$.month.total").value(650))
                .andExpect(jsonPath("$.month.sessions.length()").value(2))
                .andExpect(jsonPath("$.month.sessions[0].method").value("bit"))
                .andExpect(jsonPath("$.month.sessions[0].price").value(350))
                .andExpect(jsonPath("$.month.sessions[1].price").value(300));
        // And the calendar shows it.
        mvc.perform(as(token, get("/api/appointments?from=2026-11-01T00:00:00Z&to=2026-11-10T00:00:00Z")))
                .andExpect(jsonPath("$[0].paidMethod").value("bit"))
                .andExpect(jsonPath("$[1].price").value(300));

        // Marked by mistake: owed again.
        mvc.perform(as(token, delete("/api/appointments/" + first + "/payment"))).andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/payments?month=" + THIS_MONTH)))
                .andExpect(jsonPath("$.owing[0].total").value(350))
                .andExpect(jsonPath("$.month.total").value(300));
    }

    @Test
    void everythingAPatientOwesPaidAtOnce() throws Exception {
        String token = signUp("dana@example.com");
        String noa = addPatient(token, "נועה");
        String avi = addPatient(token, "אבי");
        book(token, noa, "2026-11-02T10:00:00+02:00", 50);
        book(token, noa, "2026-11-09T10:00:00+02:00", 50);
        book(token, avi, "2026-11-03T10:00:00+02:00", 50);
        mvc.perform(json(as(token, post("/api/patients/" + noa + "/payment")), "{\"method\":\"transfer\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paid").value(2));
        mvc.perform(as(token, get("/api/payments?month=" + THIS_MONTH)))
                .andExpect(jsonPath("$.owing.length()").value(1))
                .andExpect(jsonPath("$.owing[0].name").value("אבי"))
                .andExpect(jsonPath("$.month.total").value(700));
    }

    @Test
    void paymentsThatAreRefused() throws Exception {
        String dana = signUp("dana@example.com");
        String yossi = signUp("yossi@example.com");
        String noa = addPatient(dana, "נועה");
        String session = book(dana, noa, "2026-11-02T10:00:00+02:00", 50);
        for (String body : new String[] {"{\"method\":\"card\"}", "{}", "{\"method\":\"bit\",\"price\":-1}",
                "{\"method\":\"bit\",\"price\":10001}"}) {
            mvc.perform(json(as(dana, post("/api/appointments/" + session + "/payment")), body)).andExpect(status().isBadRequest());
        }
        mvc.perform(json(as(yossi, post("/api/appointments/" + session + "/payment")), "{\"method\":\"bit\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(as(yossi, delete("/api/appointments/" + session + "/payment"))).andExpect(status().isNotFound());
        mvc.perform(json(as(yossi, post("/api/patients/" + noa + "/payment")), "{\"method\":\"bit\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(as(yossi, get("/api/payments?month=" + THIS_MONTH))).andExpect(jsonPath("$.owing.length()").value(0));
        mvc.perform(as(dana, get("/api/payments?month=2026-13"))).andExpect(status().isBadRequest());
    }

    // --- the page ---

    @Test
    void onlyThePageMayCallFromABrowser() throws Exception {
        for (String method : new String[] {"GET", "POST", "PUT", "DELETE"}) {
            mvc.perform(options("/api/patients/1")
                            .header("Origin", "http://localhost:4200")
                            .header("Access-Control-Request-Method", method)
                            .header("Access-Control-Request-Headers", "Authorization, Content-Type"))
                    .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
        }
        String evil = mvc.perform(options("/api/patients")
                        .header("Origin", "https://evil.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andReturn().getResponse().getHeader("Access-Control-Allow-Origin");
        assertNotEquals("https://evil.example", evil);
    }

    @Test
    void healthAnswersWithoutSigningIn() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
    }
}
