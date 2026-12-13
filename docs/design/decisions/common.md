# 구현 결정 기록: 공통

이 도메인을 구현하면서 내린 선택과 트레이드오프. 오래된 항목이 위, 새 항목이 아래다. 기준은 [README](README.md).

## 아무 프로필도 지정하지 않으면 `local` 프로필로 뜬다 (`spring.profiles.default`)

- 이슈 / PR: #17 / PR #18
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

- 이슈 / PR: #17 / PR #18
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

- 이슈 / PR: #17 / PR #18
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

- 이슈 / PR: #17 / PR #18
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

## 두 서버 CI는 matrix job 하나로 돌리고, 한 서버가 실패해도 다른 서버는 끝까지 돈다 (`fail-fast: false`)

- 이슈: #25
- 날짜: 2026-12-13
- 코드: `.github/workflows/ci.yml` (`jobs.test.strategy`, `defaults.run.working-directory`)

**고민한 것**
레포 하나에 Gradle 프로젝트가 두 개(order-service, payment-service) 따로 있다. 맨 위에 `build.gradle`이 없어서 서버 폴더마다 `./gradlew`를 따로 실행해야 한다. 두 서버를 GitHub Actions에서 어떻게 나눠 돌릴까?
- job: GitHub이 빈 컴퓨터(러너) 하나를 빌려서 실행하는 작업 묶음
- matrix: 같은 job을 값만 바꿔 여러 번 돌리는 기능. `service: [order-service, payment-service]`라고 적으면 러너 두 대가 동시에 돈다

**고른 방법과 고르지 않은 방법**

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| matrix job 하나 (`service` 값 두 개) + `fail-fast: false` | step을 한 번만 쓴다. 두 서버가 같은 방식으로 검사된다는 게 코드로 보장된다. 서버가 늘면 목록에 한 줄만 추가한다 | `${{ matrix.service }}`처럼 한 번 건너 읽어야 해서 처음엔 낯설다. 서버마다 다른 step이 필요하면 `if:` 조건이 붙어 복잡해진다 | O |
| job 두 개 (`order-service:`, `payment-service:`) | job에 서버 이름이 그대로 적혀 읽기 쉽다. 서버마다 다른 설정을 넣기 쉽다 | 똑같은 step 약 20줄이 두 번 나온다. Java 버전을 올리며 한쪽만 고치는 실수가 생기기 쉽다 | X |

`fail-fast`(빨리 실패하기)는 matrix의 기본값이 `true`다. 한 서버가 실패하는 순간 다른 서버 job을 취소해서, 다른 서버가 통과하는지 알 수 없게 된다. 그래서 `false`로 둔다.

`timeout-minutes: 15`(job의 최대 실행 시간)도 함께 둔다. 적지 않으면 기본값이 6시간이라, Testcontainers가 Docker 이미지를 받다가 멈추는 식으로 테스트가 끝나지 않으면 6시간 동안 무료 사용 시간을 쓴다. 지금 job은 1분 안팎이다. (PR #27 리뷰 P3)

**얻는 것 / 잃는 것**
- 얻는 것: 두 서버가 동시에(병렬로) 돌고, PR 체크 목록에 `test (order-service)`, `test (payment-service)`로 따로 보인다. 어느 서버가 깨졌는지 바로 안다.
- 잃는 것: `uses:`로 부르는 액션에는 `working-directory`가 적용되지 않는다. 그래서 커버리지 step의 경로에는 `${{ matrix.service }}/`를 직접 붙여야 한다. 이걸 잊으면 XML을 못 찾는다.
- 잃는 것: 나중에 한 서버에만 특별한 준비(예: payment-service만 다른 DB)가 필요해지면 `if: matrix.service == '...'` 조건이 늘어 읽기 어려워진다.

**다시 볼 때**
- 서버마다 step이 크게 달라질 때: job을 서버별로 나누는 것을 다시 비교한다.
- main 브랜치 보호 규칙에 "CI 통과 필수"를 켤 때: 필수로 지정할 체크 이름이 `test (order-service)`, `test (payment-service)`다. matrix 값을 바꾸면 체크 이름도 바뀌니 보호 규칙도 같이 고친다.

## CI의 Gradle 태스크는 `test`가 아니라 `build`로 한다

- 이슈: #25
- 날짜: 2026-12-13
- 코드: `.github/workflows/ci.yml` (`빌드와 테스트` step)

**고민한 것**
CI에서 `./gradlew test`만 할까, `./gradlew build`까지 할까?
- 태스크(task): Gradle이 하는 작업 하나. `test`는 컴파일과 테스트, `build`는 컴파일 → 테스트 + 그 밖의 검사(`check`) + 실행 파일 만들기(`assemble`, jar 파일)

**고른 방법과 고르지 않은 방법**

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| `./gradlew build` | "이 PR이 main에 들어가도 배포할 jar 파일까지 만들어지는가"를 확인한다. 나중에 코드 검사 도구(예: Checkstyle)를 붙이면 `check`에 들어가서 CI를 고치지 않아도 같이 돈다. 국내 CI 예제에서 가장 흔하다 | jar를 만드는 몇 초가 더 걸린다. 그 jar는 지금 쓸 곳이 없다(배포는 6단계) | O |
| `./gradlew test` | 조금 빠르다. 하는 일이 "테스트"뿐이라 단순하다 | jar를 만들다 생기는 문제(예: 실행 클래스 설정 오류)는 배포할 때가 돼서야 안다 | X |

**얻는 것 / 잃는 것**
- 얻는 것: 테스트 통과와 빌드 성공을 한 번에 확인한다. `test`가 끝나면 `finalizedBy`로 JaCoCo XML도 만들어진다.
- 잃는 것: 실행 시간이 조금 늘어난다. 지금은 몇 초라 문제가 되지 않는다.

**다시 볼 때**
- CI 시간이 길어져 기다리기 힘들어질 때: `test`만 돌리거나, jar 생성을 배포 워크플로로 옮기는 것을 검토한다.
- 6단계 배포를 만들 때: 이 job이 만든 jar를 배포에 바로 쓸지 정한다.

## 커버리지 코멘트는 서버마다 따로 달고, 최소 기준 0%로 표시만 한다

- 이슈: #25
- 날짜: 2026-12-13
- 코드: `.github/workflows/ci.yml` (`커버리지 PR 코멘트` step), `order-service/build.gradle`, `payment-service/build.gradle` (`jacocoTestReport`)

**고민한 것**
JaCoCo(테스트가 실행한 코드 비율, 즉 커버리지를 재는 도구)의 XML 리포트를 `madrapps/jacoco-report` 액션으로 PR 코멘트에 단다. 서버가 둘이니 코멘트를 서버마다 따로 달까, 하나로 합칠까? 그리고 ADR-0004 3장대로 최소 기준 없이 "표시만" 하려면 무엇을 줘야 하나?

**고른 방법과 고르지 않은 방법**

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| 서버마다 따로 (matrix job마다 마지막 step에서 자기 XML로 코멘트) | step 하나로 끝나 설정이 짧다. matrix와 잘 맞는다. 한 서버 job이 실패해도 다른 서버 코멘트는 달린다 | PR에 코멘트가 2개 붙는다 | O |
| 하나로 합치기 (두 job이 XML을 아티팩트로 올리고, 세 번째 job이 받아서 코멘트 하나) | 코멘트가 하나라 깔끔하고 두 서버를 한 표에서 본다 | job 하나와 업로드·다운로드 step이 늘어 YAML이 약 2배가 된다. 한 서버가 실패하면 합치는 job이 돌지 않아 코멘트가 아예 없을 수 있다 | X |

- 아티팩트(artifact): job끼리 파일을 넘기려고 GitHub에 잠깐 올려 두는 결과물. job마다 러너가 달라서 파일을 직접 넘길 수 없다.

함께 정한 입력값:
- `title: ${{ matrix.service }} 커버리지` + `update-comment: true`: 커밋을 추가할 때마다 코멘트가 쌓이지 않고, 같은 제목의 코멘트를 고쳐 쓴다. 이 기능은 제목으로 예전 코멘트를 찾아서 `title` 없이는 동작하지 않는다.
- `min-coverage-overall: 0`, `min-coverage-changed-files: 0`: 이 액션은 커버리지가 기준보다 낮아도 **job을 실패시키지 않고** 코멘트의 이모지(🍏/❌)만 바꾼다. v1.8.0의 실행 코드(`dist/index.js`)를 열어 확인했다. 작업을 실패로 만드는 `setFailed`는 token·paths가 없을 때, 지원하지 않는 이벤트일 때, `continue-on-error: false`에서 오류가 날 때만 불린다. 기본값 80을 그대로 두면 1단계에서 코멘트에 ❌가 붙어 실패처럼 보여서 0으로 둔다.
- `token: ${{ secrets.GITHUB_TOKEN }}`: GitHub이 실행마다 자동으로 만들어 주는 임시 출입증. 권한은 워크플로의 `permissions`(`contents: read`, `pull-requests: write`)만 갖는다.
- `if: github.event_name == 'pull_request'`: 코멘트는 PR에서 돌 때만 단다. 워크플로가 main 푸시에서도 돌게 되었는데(다음 항목), v1.8.0은 `push` 이벤트면 그 커밋과 연결된 PR을 찾아 코멘트를 단다. 조건이 없으면 머지할 때마다 이미 닫힌 PR의 코멘트를 다시 고친다. (PR #27 리뷰 P2)
- `concurrency`(같은 그룹의 실행이 겹칠 때 정리하는 설정): `group: ci-${{ github.ref }}`로 같은 PR의 실행끼리 묶고, PR일 때만 `cancel-in-progress`(새 실행이 오면 이전 실행 취소)를 켠다. 커밋을 빠르게 두 번 올렸을 때 늦게 끝난 옛 실행이 코멘트를 옛날 숫자로 덮어쓰는 것을 막는다. main 실행은 캐시를 만드는 실행이라 취소하지 않는다. (PR #27 리뷰 P3)

**얻는 것 / 잃는 것**
- 얻는 것: 외부 서비스(Codecov 등) 가입 없이 PR 화면에서 서버별 전체 커버리지와 바뀐 파일의 커버리지를 본다.
- 잃는 것: 버전마다 입력이 달라서 함정이 많다. 확인하며 실제로 걸린 것:
  - 저장소 첫 화면(main 브랜치)의 README와 `action.yml`은 아직 나오지 않은 v2.0 기준이다. 입력 이름이 `min-coverage-changed-lines`이고 `token`이 선택이다. 실제로 쓰는 v1.8.0은 `min-coverage-changed-files`이고 `token`이 **필수**다. main 기준으로 썼다가 `token`을 빠뜨려서 IntelliJ가 "Missing required parameter"로 잡아 줬다. 빠뜨린 채 올렸다면 `'token' is missing`으로 job이 실패했을 것이다.
  - 이 액션의 `@v1` 태그는 2021년 버전에 멈춰 있다. 그래서 `@v1.8.0`처럼 정확한 버전을 적는다.
- 잃는 것: "바뀐 파일"은 JaCoCo 리포트에 들어 있는 Java 소스 파일만 센다. 설정 파일만 바꾼 PR(이 PR처럼)에서는 그 칸에 보일 것이 없다.
- 잃는 것: 기준이 없으니 커버리지가 떨어져도 막지 않는다. 숫자를 보고 사람이 판단해야 한다.
- 잃는 것: "빌드와 테스트" step이 실패하면 코멘트 step은 실행되지 않는다. 그동안 코멘트는 **마지막으로 성공한 커밋의 숫자**를 그대로 보여 준다. 실제로 일부러 실패시킨 커밋(d328380)이 올라가 있던 동안 payment-service 코멘트는 그 전 커밋의 숫자였다. 코멘트 숫자만 보지 말고 체크 목록의 ✅/❌를 함께 봐야 한다.

**다시 볼 때**
- 2단계를 마칠 때(ADR-0004 3장): 최소 기준을 정한다. 기준을 넘지 못하면 실패시키려면 액션 출력값(`coverage-overall`)을 보는 step을 따로 추가해야 한다.
- 이 액션의 v2.0이 나오거나 Dependabot이 버전을 올릴 때: 입력 이름(`min-coverage-changed-files` → `min-coverage-changed-lines`)과 `token` 필수 여부를 다시 확인한다.
- 서버가 3개 이상으로 늘어 코멘트가 많아질 때: 하나로 합치는 방법을 다시 비교한다.

## Gradle 캐시는 `setup-java`의 내장 캐시를 쓰고, 캐시 이름표는 서버 폴더의 파일로 따로 만든다

- 이슈: #25
- 날짜: 2026-12-13
- 코드: `.github/workflows/ci.yml` (`actions/setup-java`의 `cache`, `cache-dependency-path`)

**고민한 것**
러너는 매번 빈 컴퓨터라서, 그대로 두면 실행할 때마다 Gradle과 라이브러리를 처음부터 내려받는다. 한 번 받은 것을 GitHub 캐시에 저장해 두고 다시 쓰려면 어떤 도구를 쓸까? 그리고 두 서버 job이 캐시를 어떻게 나눠 쓸까?

**고른 방법과 고르지 않은 방법**

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| `actions/setup-java`의 `cache: gradle` + 서버별 `cache-dependency-path` | Java를 설치하는 공식 액션에 한 줄이면 된다. 액션이 하나 줄어든다 | 라이브러리와 Gradle 배포판만 저장한다. 빌드 결과물 캐시 같은 고급 기능이 없다 | O |
| `gradle/actions/setup-gradle` | Gradle 팀이 만든 액션이라 캐시 기능이 더 많다(설정 캐시, 캐시 정리 등) | 기본 캐시 방식(`enhanced`)이 공개되지 않은 상용 라이브러리를 쓴다(`cache-provider: basic`으로 바꿀 수 있다). 지금 규모에는 기능이 과하다 | X |

`cache-dependency-path`(캐시 이름표를 만들 파일)를 서버 폴더로 따로 준 이유: 기본값은 레포 **전체**의 `**/*.gradle*`라서 두 서버 job이 같은 이름표를 쓴다. 그러면 먼저 끝난 job이 자기 라이브러리만 저장하고, 다른 job은 "이미 있음"으로 저장하지 못한다. order-service(JPA, MySQL)와 payment-service의 라이브러리가 달라서, 한쪽은 매번 새로 받게 된다.

main 푸시에서도 워크플로를 돌린다(`on: push: branches: [main]`). GitHub Actions 캐시는 **만든 브랜치 안에서만** 다시 쓸 수 있고, 예외는 기본 브랜치(main)에서 만든 캐시 하나다. 처음에는 `pull_request`에서만 돌아서 캐시가 그 PR 전용(`refs/pull/27/merge`)으로만 저장됐다. 실제로 PR #27의 첫 실행은 order 1분 31초, payment 51초였고, 캐시가 있던 마지막 실행은 53초, 29초였다. main에는 직접 푸시하지 않으니 실제로는 PR을 머지할 때 한 번 돌아서 main 캐시를 만든다. (PR #27 리뷰 P2)

**얻는 것 / 잃는 것**
- 얻는 것: main에서 만든 캐시를 모든 PR이 가져다 써서, 새 PR의 첫 실행부터 라이브러리를 다시 받지 않는다. 서버마다 자기 캐시를 쓴다.
- 얻는 것: 머지된 뒤의 main도 빌드·테스트가 통과하는지 확인된다. PR 두 개가 따로따로는 통과해도 합쳐지면 깨질 수 있다.
- 잃는 것: 서버의 `build.gradle`을 바꾸면 그 서버의 캐시가 새로 만들어져서 그 실행은 느리다.
- 잃는 것: 머지할 때마다 CI가 한 번 더 돌아 무료 사용 시간을 쓴다. 지금은 두 서버 합쳐 1~2분이다.

**다시 볼 때**
- CI 시간이 길어지거나 빌드 결과물 캐시가 필요해질 때: `gradle/actions/setup-gradle`을 다시 비교한다.
