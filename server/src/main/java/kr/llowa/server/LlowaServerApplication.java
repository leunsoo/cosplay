package kr.llowa.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class LlowaServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(LlowaServerApplication.class, args);
    }
}
