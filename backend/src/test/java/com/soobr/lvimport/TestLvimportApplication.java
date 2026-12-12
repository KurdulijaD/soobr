package com.soobr.lvimport;

import org.springframework.boot.SpringApplication;

public class TestLvimportApplication {

	public static void main(String[] args) {
		SpringApplication.from(LvimportApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
