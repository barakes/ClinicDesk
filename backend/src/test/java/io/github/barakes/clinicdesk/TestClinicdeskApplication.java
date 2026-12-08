package io.github.barakes.clinicdesk;

import org.springframework.boot.SpringApplication;

public class TestClinicdeskApplication {

	public static void main(String[] args) {
		SpringApplication.from(ClinicdeskApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
