package com.ema.apigateway;

import com.ema.apigateway.config.settings.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({
    ApplicationSettings.class,
    AuthSettings.class,
    RepositorySettings.class,
    StorageSettings.class,
    ExecutionSettings.class
})
public class ApiGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
