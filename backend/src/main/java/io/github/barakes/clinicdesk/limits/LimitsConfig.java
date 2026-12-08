package io.github.barakes.clinicdesk.limits;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

/** How much one address may try: plenty for a clinic's day, far too little to guess passwords. */
@Configuration
public class LimitsConfig {

    private final AttemptLimiter signIns;
    private final AttemptLimiter signUps;
    private final AttemptLimiter writes;
    private final AttemptLimiter linkFailures;

    public LimitsConfig(Clock clock) {
        this.signIns = new AttemptLimiter(10, Duration.ofMinutes(15), clock);
        this.signUps = new AttemptLimiter(5, Duration.ofHours(1), clock);
        this.writes = new AttemptLimiter(600, Duration.ofHours(1), clock);
        this.linkFailures = new AttemptLimiter(20, Duration.ofMinutes(15), clock);
    }

    /** Failed sign-ins only: a therapist who signs in right isn't counted. */
    @Bean
    public AttemptLimiter signInLimiter() {
        return signIns;
    }

    @Bean
    public AttemptLimiter signUpLimiter() {
        return signUps;
    }

    /** Every change (a patient, an appointment): a day's work fits many times over. */
    @Bean
    public AttemptLimiter writeLimiter() {
        return writes;
    }

    /** Wrong links to a patient's answer page: a real link never fails, so a few is plenty. */
    @Bean
    public AttemptLimiter linkFailureLimiter() {
        return linkFailures;
    }

    @Scheduled(fixedRate = 15 * 60 * 1000)
    public void forgetOld() {
        signIns.forgetOld();
        signUps.forgetOld();
        writes.forgetOld();
        linkFailures.forgetOld();
    }
}
