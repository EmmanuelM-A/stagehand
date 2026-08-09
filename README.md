## Useful Commands

### Clean install

- `./mvnw clean install` / `mvnw.cmd clean install` - Clean, compile, test, and package the whole project.
- `./mvnw clean install -DskipTests` / `mvnw.cmd clean install -DskipTests` - Same, but skips tests.

### Local services

- `docker compose up -d` - Start the full local stack.
- `docker compose up -d postgres` - Start only Postgres.
- `docker compose up -d postgres redis rabbitmq minio` - Start the services used for local development.
- `docker compose logs -f postgres` - Follow Postgres logs.
- `docker compose down` - Stop the local stack.
- `docker compose down -v` - Stop the stack and remove volumes, including the database.

### Application

- `./mvnw -pl api-gateway spring-boot:run -Dspring-boot.run.profiles=dev` / `mvnw.cmd -pl api-gateway spring-boot:run -Dspring-boot.run.profiles=dev` - Run the API gateway with the dev profile.
- `./mvnw -pl worker-service spring-boot:run` / `mvnw.cmd -pl worker-service spring-boot:run` - Run the worker service.

### Testing

- `./mvnw test` / `mvnw.cmd test` - Run all tests.
- `./mvnw test -Dtest=UserRepositoryTest` / `mvnw.cmd test -Dtest=UserRepositoryTest` - Run one test class.
- `./mvnw test -Dtest=UserRepositoryTest#create_user_should_persist_and_assign_id` / `mvnw.cmd test -Dtest=UserRepositoryTest#create_user_should_persist_and_assign_id` - Run one test method.
- `./mvnw -pl api-gateway test` / `mvnw.cmd -pl api-gateway test` - Run tests for one module.
- `./mvnw -pl api-gateway -Dtest=UserRepositoryTest test` / `mvnw.cmd -pl api-gateway -Dtest=UserRepositoryTest test` - Run a specific module test.

### Database

- `docker compose up -d postgres` - Start only the database for local testing.
- `docker compose down -v` - Reset the database by removing the Postgres volume.
- `./mvnw -pl api-gateway test` / `mvnw.cmd -pl api-gateway test` - Run repository tests against the test database setup.
