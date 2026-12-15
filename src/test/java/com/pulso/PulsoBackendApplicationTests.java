package com.pulso;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
    "PULSO_JWT_SECRET=YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY=",
    "PULSO_VERIFICATION_DEV_MODE=true"
})
class PulsoBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
