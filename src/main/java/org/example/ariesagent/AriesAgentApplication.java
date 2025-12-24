package org.example.ariesagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;


@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
public class AriesAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(AriesAgentApplication.class, args);
    }

}
