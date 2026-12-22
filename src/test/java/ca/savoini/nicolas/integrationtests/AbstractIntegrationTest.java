package ca.savoini.nicolas.integrationtests;

import ca.savoini.nicolas.velocityengine.VelocityengineApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base class for all integration tests.
 * <p>
 * Starts the full Spring context with the {@code integration-test} profile,
 * which points the datasource at a Testcontainers PostgreSQL instance.
 * <p>
 * The application class is referenced explicitly because this package sits
 * outside {@code ca.savoini.nicolas.velocityengine}, so Spring cannot find it
 * by scanning up the package tree.
 */
@SpringBootTest(classes = VelocityengineApplication.class)
@ActiveProfiles("integration-test")
public abstract class AbstractIntegrationTest {
}
