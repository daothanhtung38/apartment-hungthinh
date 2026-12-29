package com.hungthinh.hungthinh;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="RUN_APPLICATION_CONTEXT_TEST",matches="true")
class HungthinhApplicationTests {

	@Test
	void contextLoads() {
	}

}
