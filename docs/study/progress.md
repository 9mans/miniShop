# 학습 진도

4번(학습) 세션이 주제 하나를 마칠 때마다 갱신한다. 다음 세션은 이 파일부터 읽고 이어 간다 ([04-study.md](../sessions/04-study.md)).

## 2회차 학습의 주제 목록 (지금 진행 중)

- 기준: `main`의 PR #18까지 (머지 커밋 `e80e4ff`, 2026-12-07 확인). PR #18(이슈 #17)이 첫 기능 PR이다: Docker Compose로 MySQL 8.4를 띄우고 order-service를 DB에 연결했다.
- 주제는 0번 세션 안내로 사용자가 정했다 (2026-12-07). 아래 4개가 이번 학습의 "모든 주제"다. 번호는 1회차에 이어서 붙인다.
- "왜 이렇게 했나"의 근거는 [구현 결정 기록 common.md](../design/decisions/common.md)다 (04-study.md 규칙: 기록에 없는 이유는 지어내지 않는다).

| 순서 | 주제 | 다룰 것 | 실제 코드 (PR #18) | 근거 | 상태 | 문서 |
|---|---|---|---|---|---|---|
| 5 | Docker Compose와 볼륨·healthcheck | 이미지와 컨테이너, `docker-compose.yml` 읽는 법(`services`, `image`, `ports`, `environment`, `command`), 볼륨(컨테이너를 지워도 데이터가 남는 저장 공간)과 이름 있는 볼륨, healthcheck(접속 받을 준비가 됐는지 주기적으로 확인하는 설정)와 `docker compose ps`의 `healthy`, `up -d`/`down`/`down -v` 차이, `${...}`로 `.env` 값 넣기 | `docker-compose.yml:1-25` | ADR-0007 3장(MySQL 8.4를 로컬은 Docker로), 이슈 #17(할 일과 "하지 않을 것": `spring-boot-docker-compose` 의존성을 쓰지 않은 이유) | ✅ 완료 (2026-12-09) | [05-docker-compose.md](05-docker-compose.md), [05-docker-compose-qna.md](05-docker-compose-qna.md) |
| 6 | 스프링 프로필 (`spring.profiles.default`) | 프로필이란, `application.yaml`과 `application-{프로필}.yaml`이 합쳐지는 방식, `default`와 `active`의 차이, local/test/prod를 언제 쓰나, 시작 로그 문구가 헷갈리는 점(`falling back to ... "default"`) | `order-service/src/main/resources/application.yaml:4-5`, `application-local.yaml` | common.md 1번째 항목 | ✅ 완료 (2026-12-09) | [06-spring-profiles.md](06-spring-profiles.md), [06-spring-profiles-qna.md](06-spring-profiles-qna.md) |
| 7 | `spring.config.import`로 `.env` 읽기 | 설정 값의 출처와 우선순위(환경 변수가 설정 파일보다 이긴다), `${MYSQL_USER}` 자리 표시자, `optional:`, `file:../.env[.properties]`가 실행 위치 기준인 이유, `.env`/`.env.example`과 `.gitignore`, IntelliJ Working directory 문제 | `application-local.yaml:2-3, 5-7`, `.env.example`, `docker-compose.yml:6-10` | common.md 2번째 항목 | ✅ 완료 (2026-12-13) | [07-env-config-import.md](07-env-config-import.md), [07-env-config-import-qna.md](07-env-config-import-qna.md) |
| 8 | 시간대 (JVM·MySQL·JDBC, `LocalDateTime`) | `LocalDateTime`/`Instant`/`ZoneId`의 차이, UTC와 Asia/Seoul, 세 곳(JVM, MySQL, JDBC 연결)이 각각 하는 일, `main()`에서 정하는 이유, 테스트 JVM은 Gradle로 정하는 이유, 오타가 조용히 GMT가 되는 문제, `TimeZoneIntegrationTest` 읽기(`JdbcTemplate`, AssertJ `isCloseTo`) | `docker-compose.yml:14`, `application-local.yaml:5`, `OrderServiceApplication.java:14`, `order-service/build.gradle:42-44`, `TestcontainersConfiguration.java:15-19`, `TimeZoneIntegrationTest.java` | common.md 3·4번째 항목 | ✅ 완료 (2026-12-13) | [08-timezone.md](08-timezone.md), [08-timezone-qna.md](08-timezone-qna.md) |

- **5번(Docker Compose)의 근거가 부족하다.** common.md에는 볼륨과 healthcheck를 **왜 그렇게 골랐는지**(이름 있는 볼륨 vs 폴더 연결 방식, `mysqladmin ping`과 10초·5초·5회·30초 같은 수치) 항목이 없다. 이슈 #17에는 "볼륨에 저장", "healthcheck"가 할 일로만 적혀 있다. 그래서 5번 문서는 **동작 설명과 이슈에 적힌 목적까지만** 쓰고, 고른 이유는 "기록 없음"으로 표시한다. 이유를 남기려면 1번 세션이 common.md에 항목을 추가해야 한다.
- **1회차 문서 중 PR #18로 사실이 바뀐 곳.** ✅ 2026-12-09 6번(프로필)을 하며 고쳤다 (문서 머리말과 해당 장에 "PR #18 이후" 안내 추가).
  - [02-spring-boot-basics.md](02-spring-boot-basics.md): "order-service는 DB 주소가 없어 `bootRun`이 실패한다"(8장, 10~14장), "payment-service는 8080"(8장, 13장. 이제 8081), "테스트가 `mysql:latest`를 쓴다"(5장. 이제 `mysql:8.4`). 그때의 기록은 남기고 "PR #18 이후"를 덧붙인다.
- 아직 코드가 없는 후보(개발 자동화, 프록시와 AOP, JPA 원리)는 아래 "관련 코드가 머지되면 다룰 후보"에 그대로 둔다. 다음 이슈가 CI라서 개발 자동화가 가장 먼저 들어올 것이다.

## 1회차 학습의 주제 목록 (끝남)

- 기준: `main`의 PR #1~#14 (2026-12-07 확인). 모두 문서 PR이고, 코드 변경은 `build.gradle`의 `group` 한 줄(PR #5)뿐이다. 머지된 코드는 프로젝트 생성 커밋 `e969ec5`의 뼈대(두 서버의 `*Application.java`, `build.gradle`, `application.yaml`, 기본 테스트)다.
- 아래 4개가 이번 학습의 "모든 주제"다. 2026-12-07 사용자와 함께 정했다.

| 순서 | 주제 | 다룰 것 | 근거 | 상태 | 문서 |
|---|---|---|---|---|---|
| 1 | Gradle 기초 | 컴파일, 클래스패스, Wrapper, settings/build.gradle, Groovy 문법, 플러그인, 의존성 종류, group 변경 이유 | 머지된 코드 | ✅ 완료 (2026-12-07) | [01-gradle.md](01-gradle.md), [01-gradle-qna.md](01-gradle-qna.md) |
| 2 | 스프링과 스프링 부트 기초 | 먼저 알아야 할 Java(객체, 인터페이스, 어노테이션, static), IoC 컨테이너와 빈, DI와 생성자 주입, 컴포넌트 스캔, 스프링 vs 스프링 부트, `@SpringBootApplication`, 자동 설정과 스타터, `application.yaml`, `@SpringBootTest` | 머지된 코드 + ADR-0001 5장, ADR-0007 2장 | ✅ 완료 (2026-12-07) | [02-spring-boot-basics.md](02-spring-boot-basics.md), [02-spring-boot-basics-qna.md](02-spring-boot-basics-qna.md) |
| 3 | 1단계 코딩 전 개념 (예습) | 계층 구조(Controller/Service/Repository), DTO와 `record`, 엔티티를 응답으로 내보내지 않는 이유, 공통 에러 응답과 HTTP 상태 코드, REST API 주소와 페이지 나누기, ERD(PK/FK, 주문 시점 가격), Flyway, Bean Validation | 설계 문서: ADR-0001, ADR-0007, api-spec, erd | ✅ 완료 (2026-12-07). 1단계 코드가 머지되면 실제 코드를 덧붙인다 | [03-stage1-prep.md](03-stage1-prep.md), [03-stage1-prep-qna.md](03-stage1-prep-qna.md) |
| 4 | 아키텍처 (예습) | 모놀리식과 MSA, 트랜잭션, 장애 전파와 타임아웃, 모노레포와 멀티 모듈 | 설계 문서: ADR-0005, ADR-0006 | ✅ 완료 (2026-12-07). 2·5단계 코드가 머지되면 실제 코드를 덧붙인다 | [04-architecture.md](04-architecture.md), [04-architecture-qna.md](04-architecture-qna.md) |

- **예습 주제(3, 4)**: 해당 코드는 아직 머지되지 않았다. 사용자가 "코딩 전이니까 배우고 시작하면 좋겠다"고 해서 넣었다. 머지된 **설계 문서**를 근거로 설명하고, ADR의 예시 코드는 "아직 머지되지 않은 예정 코드"라고 표시한다. 1단계 코드가 머지되면 실제 코드 경로와 줄 번호를 덧붙인다.

### 관련 코드가 머지되면 다룰 후보

| 후보 | 다룰 것 | 근거 | 언제 |
|---|---|---|---|
| 개발 자동화 | CI(GitHub Actions), JaCoCo, Dependabot, springdoc | ADR-0003, ADR-0004 | 1단계 자동화 이슈가 머지된 뒤 |
| 프록시와 AOP | `@Transactional`이 동작하는 원리 | ADR-0001 5장 | `@Transactional`을 쓴 서비스 코드가 머지된 뒤 |
| JPA 원리 | 엔티티, 영속성 컨텍스트, 변경 감지, 지연 로딩 | ADR-0007 4장 | 1~2단계 엔티티 코드가 머지된 뒤 |

## 배운 주제

- **Gradle 기초** (A): `.java` → `.class` 컴파일, 클래스패스, 빌드 태스크(`compileJava`, `test`, `bootJar`, `build`), Gradle Wrapper, `settings.gradle`과 `build.gradle`의 역할, Groovy 문법 3가지(대입, 괄호 생략 호출, `{ }` 블록), BOM으로 버전 생략, `implementation`/`compileOnly`/`runtimeOnly`/`annotationProcessor`
- **스프링과 스프링 부트 기초** (2번): 객체와 생성자, `final`, 인터페이스와 다형성, 어노테이션, `static`/`main`, IoC 컨테이너와 빈(기본 싱글톤), DI와 생성자 주입(ADR-0001 5장의 이유 3가지), 컴포넌트 스캔(시작 클래스 패키지 아래), `@Configuration`/`@Bean`, 스프링 vs 스프링 부트, `@SpringBootApplication` = 3개 합친 것, 자동 설정의 조건(`@ConditionalOnClass`, `@ConditionalOnMissingBean`), 스타터, `application.yaml`, `@SpringBootTest`와 Testcontainers `@ServiceConnection`
  - 우리 코드로 확인한 사실: order-service는 JPA 스타터 때문에 DB 주소 없이는 `bootRun`이 실패하고, payment-service는 설정 없이 8080에서 뜬다.
- **1단계 예습** (3번): HTTP 요청·응답, 메서드, 상태 코드(4xx/5xx 구분, 500 남발), `Content-Type`/`Accept`, REST 주소 규칙, 요청 처리 흐름(톰캣 → DispatcherServlet → Controller → Service → Repository), 계층 책임과 호출 방향, 도메인별 패키지, `record` DTO와 엔티티 비노출, 엔티티 규칙(Setter 금지, protected 기본 생성자, `@Builder`), `JpaRepository`와 제네릭, `Optional`과 람다, Bean Validation과 `@Valid`, Java 예외와 enum, `@RestControllerAdvice` 공통 에러 응답, `ResponseEntity`, `PageResponse<T>`와 오프셋 페이징, PK/FK/UK와 ERD, 주문 시점 가격 스냅샷, Flyway와 `ddl-auto: validate`, 단위/슬라이스/통합 테스트
- **아키텍처 예습** (4번): 실행(ADR-0005)과 보관·빌드(ADR-0006) 두 축, 모놀리식과 MSA(서비스별 DB가 기준), 분산 트랜잭션과 Saga, 트랜잭션과 "같은 DB" 조건, 주문·재고는 묶고 결제는 뗀 이유, 네트워크 호출의 세 결과(성공/실패/모름), 스레드와 장애 전파, 연결·읽기 타임아웃, 서킷 브레이커, 트랜잭션 안 외부 호출과 커넥션 고갈, 상태 머신·보상·멱등성 키, 모놀리식의 한계, 도메인 참조 방향, 모노레포·서버별 빌드·공통 모듈 없음의 트레이드오프
- **Docker Compose와 볼륨·healthcheck** (5번, 2회차): Docker가 푸는 문제(환경 차이), 이미지·컨테이너·태그, 가상 머신과 컨테이너의 차이, Docker 엔진과 Docker Desktop, `docker-compose.yml` 읽는 법, `ports`, `environment`와 `.env`(계정은 볼륨이 빌 때 처음 한 번만 만들어진다), `command`와 시작 스크립트, 볼륨(이름 있는 볼륨 vs 폴더 연결), healthcheck(`mysqladmin ping`은 로그인 거부도 성공으로 친다), `up -d`가 하는 6단계, 서비스 단위 실행, `down`과 `down -v`, Testcontainers와의 관계
- **스프링 프로필** (6번, 2회차): 프로필이 푸는 문제(환경마다 다른 설정), `application-{프로필}.yaml` 이름 규칙, 공통 파일과 프로필 파일이 합쳐지는 방식(같은 키는 프로필 파일이 이김), 설정 파일을 찾는 위치(`classpath:/`, `file:./`), `spring.profiles.default`와 `spring.profiles.active`(active를 지정하면 default는 무시), 프로필 지정 방법(실행 인자, `SPRING_PROFILES_ACTIVE`, IntelliJ), 우리 프로젝트의 local/test/prod 전략(common.md), 테스트도 local로 뜨지만 DB 접속 정보는 `@ServiceConnection`이 덮어씀, Spring Boot 4.2.0의 헷갈리는 시작 로그, 프로필은 빈을 만들기 전에 정해짐, `SpringApplication.run`의 실제 순서(`prepareEnvironment` → … → `refreshContext`), 설정 파일 2단계 읽기(`BEFORE/AFTER_PROFILE_ACTIVATION`), Environment, 빈 설계도(BeanDefinition) 목록을 먼저 모으고 나중에 생성, `@Component`와 `@Bean` 둘 다 빈, `DataSourceProperties` 바인딩
  - 우리 코드로 확인한 사실 (2026-12-09): 기본 실행은 `Setting default profiles: [local]` → DB 접속 성공, `--spring.profiles.active=prod`는 local을 안 읽어 `Failed to configure a DataSource`로 멈춘다.
- **`spring.config.import`로 `.env` 읽기** (7번, 2회차): 비밀번호를 git 밖에 두는 이유, 환경 변수와 `.env`·`.env.example`·`.gitignore`, Compose는 `.env`를 자동으로 읽지만 스프링은 안 읽는다, `optional:`·`file:`·`../`·`[.properties]` 각각의 뜻, 작업 폴더 기준 상대 경로, `${...}` 자리 표시자(못 찾으면 글자 그대로), properties 형식의 따옴표·줄 끝 주석 함정(Compose와 스프링이 다르게 읽음), 우선순위(실행 인자 > 환경 변수 > `.env` > `application-local.yaml` > `application.yaml`), common.md의 4가지 방법 비교
  - 우리 코드로 확인한 사실 (2026-12-10): `optional:` 없이 없는 파일은 시작 실패, `[.properties]` 없으면 `File extension is not known`, 환경 변수 `MYSQL_DATABASE`가 `.env`를 이김(키마다 따로), import 된 파일이 import 시킨 파일을 이김, 따옴표·주석을 스프링은 값으로 읽고 Compose는 벗긴다.
- **시간대** (8번, 2회차): `LocalDateTime`에는 시간대가 없어서 만든 곳의 기준이 다르면 9시간 어긋나고 되돌릴 수 없다, `Instant`/`LocalDateTime`/`OffsetDateTime`/`ZoneId`, UTC·오프셋·`Asia/Seoul`·서머타임, 세 곳(JVM `main()`, MySQL `--default-time-zone=+09:00`, JDBC `connectionTimeZone`)과 테스트 두 곳(Gradle `systemProperty`, Testcontainers `withCommand`), `@SpringBootTest`는 `main()`을 거치지 않는다, `TimeZoneIntegrationTest` 읽기(`JdbcTemplate.queryForObject`, 클래스 리터럴, `isCloseTo`, static import)
  - 우리 코드로 확인한 사실 (2026-12-13): `TZ=UTC`면 설정 없는 JVM은 `UTC`로 9시간 차이, `TZ=UTC ./gradlew bootRun`도 로그는 `+09:00`, `TZ=UTC`로 시간대 테스트 2개 통과, `TimeZone.getTimeZone("Asia/seoul")`과 `-Duser.timezone=Asia/seoul`은 오류 없이 GMT, `ZoneId.of("Asia/seoul")`은 예외, MySQL 컨테이너 운영체제는 UTC.
  - Q1 (`ZoneId`와 `TimeZone`을 같이 쓰는 이유): `ZoneId`는 이름을 엄격히 검사하고, 기본 시간대를 바꾸는 `setDefault`는 `TimeZone`에만 있다. `ZoneId.systemDefault()`도 안에서 `TimeZone.getDefault()`를 읽는다 (javap로 확인).
- 레포 구성(모노레포/폴리레포)과 아키텍처(모놀리식/MSA)는 서로 다른 축이다. miniShop은 모노레포 + 모놀리식 주문 서버 + 외부 결제 서버를 흉내 낸 서버다.

## 헷갈렸던 개념

다음 주제에서 다시 나오면 짚어 준다.

- **ADR-0005와 ADR-0006을 섞음.** `common` 모듈을 안 만든 이유(ADR-0006)를 "주문과 재고를 트랜잭션으로 묶기 위해서"(ADR-0005)라고 답했다. → "실행(아키텍처) vs 보관·빌드(레포)" 두 축으로 구분. 4번 아키텍처 주제에서 다시 다룬다.
- **답에서 "결과"나 "몇 군데" 같은 마지막 부분을 빠뜨리는 경향.** 결과물 폴더(`build/`), 고칠 곳의 개수(두 군데), 실제로 나는 에러 메시지 등. 과정은 잘 이해한다.
- **`gradle-wrapper.jar`를 Git에 올리는 이유.** 기준은 "다시 만들 수 있느냐".
- **Gradle 본체가 프로젝트 안에 있다고 생각함.** 프로젝트 안에는 Wrapper 파일만 있고, 본체는 `~/.gradle/wrapper/dists/`에 있다.
- **"Compose에 설정한 모든 이미지가 실행된다"고 이해함 (5번).** 실행 단위는 이미지가 아니라 `services:` 아래의 **서비스**이고, MySQL을 실제로 켜는 것은 Compose가 아니라 이미지 안의 시작 스크립트다. → 이미지(틀) / 서비스(Compose에서 이름 붙인 실행 단위) / 컨테이너(실제로 실행된 것) 세 단어를 구분. 서버를 컨테이너로 띄우는 이슈가 오면 다시 짚는다.
- **Docker 자체가 무엇인지 모른 채 시작함 (5번).** 도구를 다룰 때 "그 도구가 무슨 문제를 푸는지"부터 설명이 필요하다. 다음 주제들도 이 순서로 쓴다.
- **"`@Component`는 빈이 아니고 `@Configuration` 안의 `@Bean`만 빈"이라고 이해함 (6번, 2026-12-10).** 2번 주제 5장에서 다룬 내용을 다시 헷갈렸다. `@Bean`이라는 어노테이션 이름 때문에 "빈 = `@Bean`"으로 읽었다. → 빈은 개념(컨테이너가 관리하는 객체), `@Bean`은 등록 방법 하나. 차이는 "누가 `new` 하나". 1단계 코드(`@Service`, `@Bean RestClient`)가 머지되면 실제 코드로 다시 짚는다.
- **"컴포넌트 스캔 = 찾자마자 빈 생성"으로 이해함 (6번).** 실제로는 설계도 목록을 다 모은 뒤 생성한다. 이 순서가 `@ConditionalOnMissingBean`과 생성자 주입 순서의 바탕이라는 점을 프록시·AOP 주제에서 다시 이어 간다.
- 아직 확인하지 못한 것: 시간대(8번)는 `LocalDateTime`에 시간대가 없다는 점, 테스트 JVM을 따로 맞추는 이유를 이해했는지 질문으로 확인하지 못했다. `BaseTimeEntity`가 들어오는 1단계 첫 엔티티 이슈와 CI 이슈에서 그 코드와 CI 로그로 짧게 되짚는다. `connectionTimeZone`의 `Instant` 변환은 직접 확인하지 않았다.
- 아직 확인하지 못한 것: `.env` 읽기(7번)는 질문이 없어서 작업 폴더 기준 상대 경로, 자리 표시자가 글자 그대로 남는 것, 우선순위를 이해했는지 모른다. IntelliJ 실행이나 접속 거부 문제가 생길 때 7번 문서 5·6·8장으로 짧게 되짚는다.
- 아직 확인하지 못한 것: 스프링 프로필(6번)의 `default`/`active` 차이와 테스트의 `@ServiceConnection` 덮어쓰기는 질문이 없어서 이해했는지 모른다. `prod` 프로필이나 test 프로필이 생기는 이슈에서 그 코드로 짧게 되짚는다.
- 아직 확인하지 못한 것: Groovy 문법(괄호 생략 호출과 `{ }` 블록)을 직접 읽을 수 있는지.
- 아직 확인하지 못한 것: 스프링 기초(2번), 1단계 예습(3번), 아키텍처 예습(4번)은 질문이 없어서 어디까지 이해했는지 모른다. 특히 ADR-0005/0006 구분은 다시 확인하지 못했다. 1단계 코드가 머지되어 그 코드로 다시 볼 때, IoC·DI·컴포넌트 스캔과 계층 구조·DTO·예외 처리를 실제 코드로 짧게 되짚는다.

## 학습 상태

- **2026-12-07: 2회차 학습(PR #18 기준 주제 5~8)을 시작했다.** 2026-12-09: 5번이 끝났다. 2026-12-10: 6번이 끝났다 (질문 시간을 다시 열어 Q1~Q3, 답은 qna 문서에만 남김, PR #21로 머지). 같은 날 7번 문서를 썼다(PR #22로 머지). 2026-12-13: 7번이 끝났다(질문 없음). 같은 날 8번도 끝났다(Q1). **2회차 학습(주제 5~8)이 모두 끝났다.**
- 2026-12-07: 1회차 학습(PR #14 기준 주제 1~4)이 모두 끝났다.
- 다음 학습 세션은 새 주제 목록부터 시작한다(3회차, 번호는 9부터). 그때 할 일:
  1. PR #18 이후 머지된 PR과 코드를 확인해서 새 주제 목록을 만든다.
  2. 위 "관련 코드가 머지되면 다룰 후보"(개발 자동화, 프록시와 AOP, JPA 원리) 중 코드가 들어온 것을 목록에 넣는다.
  3. 예습 문서([03-stage1-prep.md](03-stage1-prep.md), [04-architecture.md](04-architecture.md))와 관련된 코드가 머지됐으면, 그 문서에 실제 코드 경로·줄 번호·PR 번호를 덧붙이고 [설명용] 코드와 다른 점을 고친다.
  4. "헷갈렸던 개념"과 "아직 확인하지 못한 것"을 실제 코드로 짧게 되짚는다.

## 진행 방식 메모

- **2026-12-10부터 질문 시간의 질문과 답은 모두 qna 문서에 남기고, 주제 문서 본문은 바꾸지 않는다** (사용자 결정: "질문은 다 남겨야지", "본문에 반영하지 말고 qna에 넣어야지"). 다른 문서에 이미 있는 내용이어도 질문이면 qna에 빠짐없이 적는다. qna 문서의 "본문 반영 후보" 표에는 "본문에 반영하지 않음"으로 적는다. 6번 Q1~Q3을 한때 본문 10장에 넣었다가 같은 날 되돌렸다. 그 전에 반영한 5번 Q1·Q2(`05-docker-compose.md` 1장, 10장)는 그때 사용자 OK를 받은 것이라 그대로 둔다. 2026-12-13 PR #24로 [04-study.md](../sessions/04-study.md) 3·4에 반영됐다 (예전 규칙 "사용자가 OK하면 주제 문서 본문에도 반영한다"를 대신함).
- **2026-12-09부터 학습 문서 파일 이름 앞에 주제 번호를 두 자리로 붙인다** (사용자 요청). 형식: `{번호}-{주제}.md`, `{번호}-{주제}-qna.md`. 예: `05-docker-compose.md`, `05-docker-compose-qna.md`. 번호는 이 파일 주제 목록의 "순서"이고, 회차가 바뀌어도 이어서 붙인다(1회차 1~4, 2회차 5~8). `progress.md`는 번호 없이 둔다(모든 문서의 목차 역할).
  - 같은 날 1~6번 문서의 이름을 모두 바꾸고 문서 안 링크도 고쳤다.
  - 2026-12-13 PR #24로 [04-study.md](../sessions/04-study.md) 1·2·4에 반영됐다. 다음 회차는 09부터 붙인다.

- 2026-12-07부터 "주제 문서 한 번에 → 질문 시간 → Q&A 문서 → 다음 주제 여부 묻기" 방식이다 ([04-study.md](../sessions/04-study.md)). 사용자가 직접 정했다.
