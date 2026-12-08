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
