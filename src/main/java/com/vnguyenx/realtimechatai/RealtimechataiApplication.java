package com.vnguyenx.realtimechatai;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import jakarta.annotation.PostConstruct;

@SpringBootApplication
public class RealtimechataiApplication {

	public static void main(String[] args) {
		SpringApplication.run(RealtimechataiApplication.class, args);
	}

	 @PostConstruct
    void initTimezone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

}
