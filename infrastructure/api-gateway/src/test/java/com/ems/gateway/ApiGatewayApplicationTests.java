package com.ems.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class ApiGatewayApplicationTests {

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		TestCertificate.register(registry);
	}

	@Test
	void contextLoads() {
	}

}
