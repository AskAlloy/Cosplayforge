package com.horizon.Cosplayforge;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class CosplayforgeApplication {

	public static void main(String[] args) {
		SpringApplication.run(CosplayforgeApplication.class, args);
	}

}
