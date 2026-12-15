package com.ema.apigateway.config;

import com.ema.apigateway.config.settings.StorageSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

@Configuration
public class StorageConfig {

    private static StaticCredentialsProvider credentials(StorageSettings storageSettings) {
        return StaticCredentialsProvider.create(
            AwsBasicCredentials.create(storageSettings.accessKey(), storageSettings.secretKey())
        );
    }

    @Bean
    public S3Client s3Client(StorageSettings storageSettings) {
        return S3Client.builder()
            .endpointOverride(URI.create(storageSettings.endpoint()))
            .region(Region.of(storageSettings.region()))
            .credentialsProvider(credentials(storageSettings))
            .forcePathStyle(true)
            .build();
    }

    @Bean
    public S3Presigner s3Presigner(StorageSettings storageSettings) {
        return S3Presigner.builder()
            .endpointOverride(URI.create(storageSettings.endpoint()))
            .region(Region.of(storageSettings.region()))
            .credentialsProvider(credentials(storageSettings))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build();
    }
}
