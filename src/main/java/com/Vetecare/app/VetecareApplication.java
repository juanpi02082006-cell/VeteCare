package com.Vetecare.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class VetecareApplication {

	public static void main(String[] args) {
		// Conexiones salientes por IPv4: en algunos servidores la ruta IPv6 deja las peticiones colgadas
		System.setProperty("java.net.preferIPv4Stack", "true");
		SpringApplication.run(VetecareApplication.class, args);
	}

}
