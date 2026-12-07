# 구현 결정 기록: 공통

이 도메인을 구현하면서 내린 선택과 트레이드오프. 오래된 항목이 위, 새 항목이 아래다. 기준은 [README](README.md).

## 아무 프로필도 지정하지 않으면 `local` 프로필로 뜬다 (`spring.profiles.default`)

- 이슈 / PR: #17 / PR #(PR을 만든 뒤 채운다)
- 날짜: 2026-12-07
- 코드: `order-service/src/main/resources/application.yaml` (`spring.profiles.default`), `order-service/src/main/resources/application-local.yaml`

**고민한 것**
프로필(local, test, prod처럼 환경마다 다른 설정을 고르는 이름표)을 아무것도 지정하지 않고 `./gradlew bootRun`이나 IntelliJ ▶로 실행하면 어떤 설정으로 떠야 하나? DB 주소는 `application-local.yaml`에만 있어서, 이 파일을 읽지 않으면 "DataSource(DB 연결 통로)를 만들 수 없다"는 오류로 멈춘다. (2차 리뷰 P2-7)

프로필마다 쓰는 때는 이렇게 정했다.

| 프로필 | 언제 | 설정 |
|---|---|---|
| `local` | 개발자 컴퓨터에서 실행할 때. 아무것도 지정하지 않으면 이것 | `application-local.yaml`: Docker Compose의 MySQL 주소, `.env`에서 읽는 계정 |
| test (따로 만들지 않음) | `./gradlew test` | 기본 프로필(`local`)로 뜨지만, DB 접속 정보는 Testcontainers의 `@ServiceConnection`이 테스트용 MySQL로 덮어쓴다 |
| `prod` | 운영 배포. `SPRING_PROFILES_ACTIVE=prod`로 반드시 지정한다 | 아직 없음. API 문서 이슈에서 Swagger를 끌 때 만든다 |

**고른 방법과 고르지 않은 방법**

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| 기본을 `local`로 (`spring.profiles.default: local`) | `./gradlew bootRun`이나 IntelliJ ▶만으로 local로 뜬다. 이름 그대로 "지정이 없을 때만" 쓰는 값이라, `prod`를 지정하면 `local`은 아예 켜지지 않는다 | 운영에서 `prod` 지정을 깜빡하면 local 설정으로 뜬다. 테스트도 local 설정을 읽는다 | O |
| 기본 없음 (실행할 때마다 지정) | 어떤 환경인지 항상 명시하니 다른 환경 설정이 섞이지 않는다 | 매번 `./gradlew bootRun --args='--spring.profiles.active=local'`이나 IntelliJ 설정이 필요하다. 깜빡하면 DataSource 오류로 멈춘다 | X |
| `spring.profiles.active: local`을 `application.yaml`에 적기 | 국내 예제에 흔하다. 효과는 첫 번째와 거의 같다 | "지정이 없을 때만 쓰는 값"이라는 뜻이 이름에 드러나지 않는다 | X |

**얻는 것 / 잃는 것**
- 얻는 것: 레포를 처음 받은 사람도 `.env` 만들기 → `docker compose up -d` → `./gradlew bootRun`만으로 서버를 띄운다.
- 잃는 것: 운영 배포에서 `SPRING_PROFILES_ACTIVE=prod`를 빠뜨리면 local 설정으로 뜬다. 지금은 localhost의 DB를 못 찾아 바로 멈추지만, local에 Swagger 켜기 같은 설정이 늘면 위험해진다.
- 잃는 것: 테스트도 local 프로필로 떠서 `application-local.yaml`을 읽는다. DB 접속 정보는 `@ServiceConnection`이 덮어쓰지만, 다른 local 설정(로그 레벨 등)이 생기면 테스트에 섞인다.
- 헷갈리는 점: Spring Boot 4.2.0에서는 시작 로그가 `No active profile set, falling back to 1 default profile: "default"`로 찍힌다. 하지만 설정 trace 로그에 `Setting default profiles: [local]`이 나오고, `application-local.yaml`에만 있는 DB 주소로 접속에 성공하므로 local은 적용된 것이다. 그래서 프로필 확인은 이 로그 문구 대신 `HikariPool-1 - Start completed.`로 한다.

**다시 볼 때**
- `prod` 프로필과 배포를 만들 때: 배포 설정에서 `prod` 지정이 빠지지 않는지 확인한다.
- local 설정 중 테스트에 섞이면 안 되는 값이 생길 때: 그때 test 프로필 도입을 검토한다.

## 로컬 비밀 값은 루트 `.env` 하나를 Docker Compose와 스프링이 함께 읽는다

- 이슈 / PR: #17 / PR #(PR을 만든 뒤 채운다)
- 날짜: 2026-12-07
- 코드: `docker-compose.yml` (`environment`), `.env.example`, `order-service/src/main/resources/application-local.yaml` (`spring.config.import`, `${MYSQL_...}`)

**고민한 것**
DB 비밀번호를 git에 올라가는 파일에 적지 않으려면 어디에 두고 어떻게 읽어야 하나? Docker Compose는 같은 폴더의 `.env`를 자동으로 읽지만, 스프링은 `.env`를 저절로 읽지 않는다. (2차 리뷰 P2-7)

**고른 방법과 고르지 않은 방법**

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| 스프링이 `.env`를 직접 읽기 (`spring.config.import: optional:file:../.env[.properties]`, local 프로필에만) | 값이 `.env` 한 곳에만 있다. 새 의존성이 없다. `optional:`이라 `.env`가 없는 운영과 CI에서는 건너뛰고 환경 변수를 쓴다 | `../.env`가 실행 위치 기준이라, 다른 폴더에서 실행하면 못 찾는다. properties 문법으로 읽어서 값에 따옴표나 줄 끝 주석을 쓸 수 없다 | O |
| 운영체제 환경 변수로 넘기기 (터미널 `export`, IntelliJ Environment variables) | 운영에서 쓰는 방식과 같다. 스프링 설정에 파일 경로가 들어가지 않는다 | 터미널마다, IntelliJ에 따로 넣어야 한다. 같은 값이 `.env`와 IntelliJ 두 곳에 생겨 하나만 바꾸면 어긋난다 | X |
| `spring-dotenv` 라이브러리 | `.env`를 자동으로 읽어 준다 | 새 의존성이라 근거 ADR이 필요하다. 설정 한 줄로 되는 일에 라이브러리는 과하다 | X |
| `application-local.yaml`에 비밀번호를 직접 적기 | 가장 간단하고 실무에서도 흔하다 | 이슈 조건("git에 올라가는 파일에 비밀번호를 적지 않는다")에 어긋난다 | X |

**얻는 것 / 잃는 것**
- 얻는 것: `.env.example`을 복사해 비밀번호만 채우면 Compose와 서버가 같은 값을 쓴다. DB 이름과 계정도 같은 키(`MYSQL_DATABASE`, `MYSQL_USER`)를 써서, Compose가 만든 DB와 서버가 찾는 DB가 어긋나지 않는다.
- 얻는 것: 운영체제 환경 변수는 설정 파일보다 우선순위가 높다. 운영에서는 `.env` 없이 같은 이름의 환경 변수만 넘기면 같은 yaml이 그대로 동작한다.
- 잃는 것: `optional:`이라 `.env`를 못 찾아도 시작 단계에서는 오류가 나지 않고, DB 접속 단계에서야 실패한다. 실제로 IntelliJ 실행 설정의 Working directory가 레포 맨 위 폴더일 때 `../.env`가 `Developer/.env`를 가리켜서 `Access denied for user '${MYSQL_USER}'`가 났다. Working directory를 `$MODULE_WORKING_DIR$`(order-service 폴더)로 바꿔 해결했다.
- 잃는 것: 예전에 터미널에서 `export`해 둔 같은 이름의 환경 변수가 남아 있으면, `.env`보다 그 값이 이긴다. `.env`가 맞는데 접속이 거부되면 이것을 의심한다.

**다시 볼 때**
- 서버를 Docker 이미지로 만들 때: 그때는 Compose의 `env_file`이나 환경 변수로 넘기고, 이 import 줄은 local 프로필에만 남는다.
- 비밀 값이 많아지거나 운영 서버가 생길 때: 비밀 값 관리 도구 도입을 0번 세션에 ADR로 요청한다.

## 시간대는 JVM, MySQL, JDBC 연결 모두 Asia/Seoul(+09:00)로 맞춘다

- 이슈 / PR: #17 / PR #(PR을 만든 뒤 채운다)
- 날짜: 2026-12-07
- 코드: `docker-compose.yml` (`--default-time-zone=+09:00`), `order-service/src/main/resources/application-local.yaml` (`connectionTimeZone=Asia/Seoul`), `order-service/src/test/java/com/minishop/orderservice/TestcontainersConfiguration.java` (`withCommand`), JVM은 다음 항목

**고민한 것**
`LocalDateTime`은 시간대 정보 없이 "몇 시 몇 분"만 담는다. 서버가 만든 시각(`LocalDateTime.now()`)과 DB가 만든 시각(`NOW()`, `DEFAULT CURRENT_TIMESTAMP`)의 기준이 다르면, 같은 순간이 9시간 어긋나게 저장된다. Docker와 GitHub Actions는 따로 정하지 않으면 UTC(세계 표준시, 한국보다 9시간 느림)다. 세 곳(JVM, MySQL, JDBC 연결)을 어느 기준으로 맞출까? (2차 리뷰 P2-6)

**고른 방법과 고르지 않은 방법**

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| Asia/Seoul | DB를 조회하거나 로그를 볼 때 한국 시각 그대로 읽힌다. 국내 전용 서비스에서 흔하다. 한국은 서머타임이 없어 시각이 갑자기 1시간 바뀌는 문제도 없다 | 기본값이 UTC인 곳(Docker Compose, Testcontainers, CI)을 전부 바꿔야 한다. 한 곳이라도 빠뜨리면 그 환경에서만 9시간 어긋난다 | O |
| UTC | 컨테이너와 CI의 기본값이라 설정할 곳이 적다. 여러 지역에 서버를 두는 서비스의 표준이다 | 사람이 볼 때마다 9시간을 더해야 한다. 응답에 한국 시각을 보여 주려면 변환해야 하는데, `LocalDateTime`에는 변환할 정보가 없다 | X |

곳마다 이렇게 맞췄다.
- MySQL: `--default-time-zone=+09:00`. `Asia/Seoul` 같은 이름은 MySQL 안에 시간대 표가 있어야 알아듣지만, 숫자는 표 없이도 동작한다. 한국은 서머타임이 없어서 둘은 1년 내내 같다.
- JDBC 연결: `connectionTimeZone=Asia/Seoul`. 드라이버에게 DB의 시간대를 알려 줘서, JVM 시간대와 상관없이 `Instant`·`Timestamp` 같은 타입의 변환이 맞게 한다. `LocalDateTime`은 변환 없이 숫자 그대로 저장된다.
- 테스트용 MySQL: Testcontainers의 `withCommand`에 Compose와 같은 옵션을 준다. 없으면 테스트에서만 UTC가 된다.
- JVM: 다음 항목.

**얻는 것 / 잃는 것**
- 얻는 것: 서버와 DB가 만든 시각이 같다. 확인 결과: `SELECT @@global.time_zone, @@session.time_zone, NOW();` → `+09:00 | +09:00 | 2026-12-07 19:06:09`(실행한 한국 시각과 같음). 테스트 `TimeZoneIntegrationTest`의 `now_dbAndServer_withinOneMinute`가 DB의 `NOW()`와 서버의 `LocalDateTime.now()`가 1분 안인지 확인한다.
- 잃는 것: 새 환경(CI, 배포)이 생길 때마다 시간대를 맞춰야 하고, 빠뜨리면 그 환경에서만 문제가 난다. 나중에 해외 서비스로 커지면 UTC로 바꾸는 일이 커진다(이미 저장된 데이터 변환 포함).

**다시 볼 때**
- 해외 사용자나 다른 지역 서버가 생길 때: UTC와 `Instant`/`OffsetDateTime` 전환을 검토한다. 큰 결정이라 ADR로 남긴다.
- CI를 만들 때(다음 이슈): Gradle 테스트 옵션과 Testcontainers 설정으로 테스트는 맞지만, CI에 다른 컨테이너가 추가되면 시간대를 확인한다.
- payment-service가 시각을 기록하게 될 때: 다음 항목의 JVM 설정이 그쪽에도 필요하다.

## JVM 시간대는 `main()`에서 정하고, 테스트 JVM은 Gradle `systemProperty`로 정한다

- 이슈 / PR: #17 / PR #(PR을 만든 뒤 채운다)
- 날짜: 2026-12-07
- 코드: `order-service/src/main/java/com/minishop/orderservice/OrderServiceApplication.java` (`main`), `order-service/build.gradle` (`tasks.named('test')`), `order-service/src/test/java/com/minishop/orderservice/TimeZoneIntegrationTest.java`

**고민한 것**
`LocalDateTime.now()`는 JVM의 기본 시간대로 지금 시각을 만든다. Mac은 원래 서울이지만 CI와 Docker는 UTC다. 어디에서 정해야 `bootRun`, IntelliJ 실행, 운영 jar 실행, 테스트를 모두 덮을까? `@SpringBootTest` 테스트는 `main()`을 거치지 않고 스프링을 띄운다.

**고른 방법과 고르지 않은 방법**

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| `main()`에서 `SpringApplication.run` 앞에 `TimeZone.setDefault` + Gradle `test`에 `systemProperty 'user.timezone', 'Asia/Seoul'` | 둘 다 스프링이 시작하기 전에 정해진다. 실행 경로는 `main` 한 곳, 테스트는 `build.gradle` 한 곳이다 | 두 곳을 관리해야 한다. test 옵션을 빠뜨리면 CI에서만 테스트가 UTC가 된다 | O |
| `@PostConstruct` 메서드에서 `TimeZone.setDefault` | 한 곳만 고치면 테스트까지 덮는다. 국내 블로그에 가장 흔하다 | 스프링이 절반쯤 뜬 뒤에 바뀌어서, 그 전에 찍힌 로그나 먼저 만들어진 객체는 예전 시간대를 쓴다. JVM 전체 설정을 빈(스프링이 관리하는 객체) 하나가 바꾸는 구조라 원인을 찾기 어렵다 | X |
| JVM 실행 옵션 `-Duser.timezone=Asia/Seoul`만 쓰기 | JVM이 켜지는 순간부터 정해져서 가장 확실하다. 코드를 건드리지 않는다 | `bootRun`, `test`, IntelliJ, 운영 실행 명령마다 넣어야 해서 한 곳을 빠뜨리기 쉽다. IntelliJ ▶는 Gradle을 거치지 않는다 | X |

오타 대비도 했다.
- `TimeZone.getTimeZone("Asia/Seoul")`처럼 글자를 바로 주면, `"Asia/seoul"` 같은 오타가 나도 오류 없이 GMT가 된다. 그래서 `TimeZone.getTimeZone(ZoneId.of("Asia/Seoul"))`로 써서, 모르는 이름이면 그 자리에서 실패하게 했다.
- Gradle의 `user.timezone` 오타는 JVM이 잡아 주지 않는다. 그래서 `TimeZoneIntegrationTest`의 `systemDefaultZone_testJvm_isAsiaSeoul`로 테스트 JVM의 시간대를 확인한다.

**얻는 것 / 잃는 것**
- 얻는 것: 모든 실행 경로와 테스트가 서울 시각을 쓴다. 확인 결과: 운영체제 시간대를 UTC로 바꾼 `TZ=UTC ./gradlew bootRun`에서도 로그 시각이 `2026-12-07T19:04:43.464+09:00`으로 찍혔다. 같은 조건에서 설정 없는 Java 프로그램은 `UTC`를 출력했다.
- 잃는 것: Mac은 원래 서울이라 test 옵션을 빼도 테스트가 통과한다. 이 옵션이 실제로 일하는 곳은 UTC인 CI뿐이라, 로컬에서는 빠진 것을 알기 어렵다.
- 잃는 것: `main()`도 Gradle `test`도 거치지 않는 실행 방법이 생기면(예: IntelliJ가 테스트를 Gradle 없이 직접 실행하도록 설정) 그 경로에는 적용되지 않는다.

**다시 볼 때**
- 서버를 Docker 이미지로 만들 때: 이미지에 `TZ` 환경 변수나 `-Duser.timezone`을 넣는 방법과 다시 비교한다.
- payment-service가 시각을 기록하게 될 때: 같은 방식으로 맞춘다.
