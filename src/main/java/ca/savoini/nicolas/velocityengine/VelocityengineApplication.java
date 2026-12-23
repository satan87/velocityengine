package ca.savoini.nicolas.velocityengine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VelocityengineApplication {

	public static void main(String[] args) {

		SpringApplication.run(VelocityengineApplication.class, args);
	}

}
