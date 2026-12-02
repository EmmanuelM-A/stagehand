package com.ema.workerservice.config;

import com.ema.workerservice.config.settings.StorageSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;

@Configuration
public class StorageConfig {

    @Bean
    public S3Client s3Client(StorageSettings storageSettings) {
        return S3Client.builder()
            .endpointOverride(URI.create(storageSettings.endpoint()))
            .region(Region.of(storageSettings.region()))
            .forcePathStyle(true)
            .build();
    }
}
