package ca.savoini.nicolas.integrationtests;

import ca.savoini.nicolas.velocityengine.VelocityengineApplication;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Runs the application as a real server for manual testing (Postman, curl, ...).
 * <p>
 * Starts the full app on the configured port (8080 by default) with the
 * {@code integration-test} profile, so the only database is the Testcontainers
 * PostgreSQL instance. The test then blocks forever; stop it from the IDE.
 * <p>
 * Tagged {@code standalone} and excluded from the Maven build (see the surefire
 * configuration in pom.xml), so {@code mvn test} never hangs on it.
 * Run it on demand from IntelliJ.
 */
@Slf4j
@Disabled
@Tag("standalone")
@SpringBootTest(classes = VelocityengineApplication.class,
		webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
class VelocityEngineStandaloneIntegrationTest extends AbstractIntegrationTest {

	private static final long SLEEP_MILLIS = 60_000L;

	@LocalServerPort
	private int port;

	@Test
	void runStandalone() {
		log.info("Velocity engine running at http://localhost:{} (Testcontainers PostgreSQL). Stop the test to shut down.", port);
		while (true) {
			try {
				Thread.sleep(SLEEP_MILLIS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				log.info("Standalone run interrupted, shutting down.");
				return;
			}
		}
	}

}
