# Development Guide

## Maven Basics

Maven runs phases in a fixed order. Asking for a later phase runs every phase before first.

```
validate → compile → test → package → verify → install
```

So `install` already includes `compile` and `test`. Running `mvnw clean compile test package install` wastes time, because `install` on its own does all of them.

`clean` sits outside the chain. Deletes the `target/` folder, and nothing else.

### What each phase gives you

| Phase | Result |
|---|---|
| `compile` | `.class` files in `target/classes` |
| `test` | Unit tests run against those classes |
| `package` | A jar in `target/` |
| `install` | Jar copied to your local `~/.m2` repository, so other modules see the change |

## Which Command When

**Day to day, while writing code**

```bash
./mvnw -pl api-gateway test
```

Compiles and runs tests for one module. Fastest loop.

**After changing a shared module other modules depend on**

```bash
./mvnw clean install -DskipTests
```

Downstream modules read the shared module from `~/.m2`, not from your source folder. Skipping the install step leaves them building against the old version.

**Before pushing**

```bash
./mvnw clean install
```

Full build with tests, same as CI runs.

**Running the app**

```bash
docker compose up -d postgres redis rabbitmq minio
./mvnw -pl api-gateway spring-boot:run -Dspring-boot.run.profiles=dev
```

Start the services first. Spring fails at startup with connection errors when Postgres is not up yet.

## When to Clean

Skip `clean` most of the time. Maven only recompiles changed files, so leaving `target/` alone saves a lot of waiting.

Add `clean` when:

- You renamed or deleted a class, and stale `.class` files linger in `target/classes`
- You edited `pom.xml` dependencies or versions
- You changed anything under `src/main/resources`, and old config keeps loading
- The error message points at a file path inside `target/` for no clear reason
- The build behaves in a way the source code does not explain

## Useful Flags

| Flag | Effect |
|---|---|
| `-DskipTests` | Compiles tests, skips running them |
| `-Dmaven.test.skip=true` | Skips compiling tests too, slightly faster, hides compile errors in test code |
| `-pl api-gateway` | Build one module |
| `-pl api-gateway -am` | Build one module plus the modules depends on |
| `-o` | Offline, no dependency downloads |
| `-T 1C` | Parallel build, one thread per CPU core |
| `-q` | Quiet, errors and test failures only |
| `-X` | Full debug output, use when a build failure makes no sense |

## Tips

Use `mvnw`, never a system-installed `mvn`. The wrapper pins the Maven version so every machine builds the same way. On Windows use `mvnw.cmd`, on macOS and Linux use `./mvnw`.

Run `-DskipTests` freely during development, but never as the last build before a push.

`spring-boot:run` reads compiled classes from `target/classes`. IntelliJ compiles on save into the same folder, so both stay in sync.

A first build downloads the full dependency tree and takes several minutes. Later builds pull from the local cache and finish in seconds.

Speed up a slow full build with parallel mode:

```bash
./mvnw -T 1C clean install
```

When one test fails and hides the rest, run the failing class alone:

```bash
./mvnw -pl api-gateway test -Dtest=UserRepositoryTest
```

Test failures print to the console, and full reports land in `target/surefire-reports/`.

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
- `./mvnw test -pl api-gateway -Dtest="com/ema/apigateway/PACKAGE/**/*Test"` - Runs all test under the package and ITS SUBDIRECTORIES
- `./mvnw test -pl api-gateway -Dtest="com/ema/apigateway/PACKAGE/*Test"` - Runs only the tests under the package

### Database

- `docker compose up -d postgres` - Start only the database for local testing.
- `docker compose down -v` - Reset the database by removing the Postgres volume.
- `./mvnw -pl api-gateway test` / `mvnw.cmd -pl api-gateway test` - Run repository tests against the test database setup.

## Common Problems

**Changes to a shared module have no effect**

Run `./mvnw clean install -DskipTests` at the root. Downstream modules read the installed jar.

**Tests fail on connection errors**

Postgres is down. Run `docker compose up -d postgres` and retry.

**Build fails after a git pull**

Dependencies changed. Run `./mvnw clean install`.

**Old behaviour persists after an edit**

Stale output in `target/`. Add `clean`.

## Reading Spring Boot Errors

### 1. Read the first line

The exception type and message usually contain the whole answer.

```
Cannot serialize JWS Payload to JSON. Cause: Unable to serialize object of type
DefaultClaims: Java 8 date/time type `java.time.Instant` not supported by default
(through reference chain: DefaultClaims["expires_at"])
```

That names the failing type and the exact field. No stack needed.

### 2. Jump to the last `Caused by`

Spring wraps exceptions in layers. Only the deepest one is real.

```
UnsatisfiedDependencyException: Error creating bean 'authenticationFilter'
Caused by: BeanCreationException: ... bean 'jwtService'
Caused by: BeanInstantiationException: Constructor threw exception
Caused by: NullPointerException: AuthSettings.accessTokenSecret() is null   ← the bug
```

Everything above the last one describes the blast radius, not the cause.

### 3. Find your first frame

Scan down the `at` lines until you see your own package.

```
at io.jsonwebtoken.impl.io.NamedSerializer.doSerialize      ← library
at io.jsonwebtoken.impl.DefaultJwtBuilder.compact           ← library
at com.ema.apigateway.auth.services.JwtService:74           ← YOU. Start here.
at com.ema.apigateway.auth.services.AuthService.login       ← how you got there
```

Open that file at that line number.

### 4. No frame of yours? It's config, not code

Missing table, unsupported database, missing bean. Look at your yml, pom, or migrations instead.

## Ignore These Frames

| Pattern | What it is |
|---|---|
| `jdk.internal.reflect.*`, `Method.invoke` | Reflection plumbing |
| `$$SpringCGLIB$$`, `org.springframework.aop.*` | Proxy interception |
| `ReflectiveMethodInvocation.proceed` (repeating) | Interceptor chain |
| `org.apache.catalina.*`, `org.apache.coyote.*` | Tomcat receiving the request |
| `... 112 common frames omitted` | Same as the frames above |

Your bug is never in these.

## Two Things Worth Knowing

**Startup failures cascade.** One broken bean fails every bean that depends on it. Fifty errors usually means one problem.

**A new error is progress.** Each fix exposes the next failure down the path. Expect the error to change rather than disappear.

## Real Examples

| Error | First line said | Fix location |
|---|---|---|
| `missing table [file_metadata]` | Schema does not match entities | Flyway migration |
| `Unsupported Database: PostgreSQL 16.11` | Flyway lacks a dialect | pom.xml |
| `pattern must start with a /` | Bad request matcher | AuthConfig line 40 |
| `No EntityManager with actual transaction` | Missing transaction | Service method |
| `Instant not supported by default` | Bad JWT claim type | JwtService line 74 |

Every one was solvable from the first line plus one line number.
## Sample Data

`data/sample/products.csv` has 200 orders (January to June 2026) for trying workflows by hand. Upload it on the Files
page, or pick it when starting a run.

| Column | Notes |
|---|---|
| `id` | `ORD-00001` to `ORD-00200` |
| `date` | ISO dates, oldest first |
| `product_type` | Electronics, Groceries, Clothing, Home & Garden, Books |
| `product_name` | A few products per type |
| `region` | North, South, East, West. Some values have stray spaces (e.g. `West  `) |
| `sales_channel` | Online, In-store. Some values have a leading space |
| `qty` | Whole numbers, mostly 1 to 3 |
| `unit_price`, `amount` | Two decimals; `amount = qty × unit_price` |
| `payment_status` | PAID (150), PENDING (35), REFUNDED (15) |

### Step configs to try

| Step | Config | Expect |
|---|---|---|
| Validate CSV | Required `id, date, amount`; numeric `qty, unit_price, amount`; max rows `500` | Passes |
| Validate CSV | Max rows `100`, or required column `discount` | Fails with the reason |
| Transform | `trim`; rename `qty` → `quantity`; filter `payment_status` equals `PAID`; select `date, product_type, region, quantity, amount` | 150 rows, five columns |
| Transform | Filter `region` equals `West`, with no `trim` first | Padded `West` rows are dropped, so fewer rows than with `trim` |
| Build report | Group by `product_type`; sum `quantity, amount` (after the Transform above) | One row per product type |
| Build report | No group by; sum `amount` | One total row |
| Build report | Group by `region` without a `trim` first | `West` and `West  ` show up as separate groups |
| Send email | Any message, placed last | Email (or log line) when the run completes |
