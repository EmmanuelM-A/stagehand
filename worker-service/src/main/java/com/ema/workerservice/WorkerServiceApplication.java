package com.ema.workerservice;

import com.ema.workerservice.config.settings.NotificationSettings;
import com.ema.workerservice.config.settings.StorageSettings;
import com.ema.workerservice.config.settings.WorkerSettings;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({WorkerSettings.class, StorageSettings.class, NotificationSettings.class})
public class WorkerServiceApplication {
  public static void main(String[] args) {
    SpringApplication.run(WorkerServiceApplication.class, args);
  }
}
