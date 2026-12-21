package com.call91;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class Call91Application {

	public static void main(String[] args) {
		SpringApplication.run(Call91Application.class, args);
	}

}
