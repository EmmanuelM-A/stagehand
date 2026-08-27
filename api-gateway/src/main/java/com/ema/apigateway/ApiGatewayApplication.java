package com.ema.apigateway;

import com.ema.apigateway.config.settings.ApplicationSettings;
import com.ema.apigateway.config.settings.AuthSettings;
import com.ema.apigateway.config.settings.ServerSettings;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({
    ApplicationSettings.class,
    AuthSettings.class,
    ServerSettings.class
})
public class ApiGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
