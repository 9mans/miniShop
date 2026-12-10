# 스프링 프로필: 환경마다 설정을 바꿔 끼우기 (`spring.profiles.default`)

- 기준: `main` (PR #18 머지 커밋 `e80e4ff`, 이슈 #17). Spring Boot 4.2.0, Java 21
- 앞 주제: [05-docker-compose.md](05-docker-compose.md) (MySQL 띄우기), [02-spring-boot-basics.md](02-spring-boot-basics.md) 10장(`application.yaml`), 12장(서버 시작 과정)
- 다음 주제와 나눈 것: `application-local.yaml`의 `spring.config.import`와 `${MYSQL_USER}`가 **어떻게 값을 읽는지**는 7번 주제([07-env-config-import.md](07-env-config-import.md), 예정)에서 다룬다. 여기서는 "**어느 파일이** 읽히는가"만 본다.

### 이 문서가 다루는 실제 코드

| 파일 | 줄 | 언제 들어왔나 |
|---|---|---|
| `order-service/src/main/resources/application.yaml` | 1~5 (전체), 특히 4~5 `spring.profiles.default: local` | 1~3줄은 프로젝트 생성 커밋 `e969ec5`, 4~5줄은 PR #18 |
| `order-service/src/main/resources/application-local.yaml` | 1~7 (전체) | PR #18 |
| `payment-service/src/main/resources/application.yaml` | 5~6 (`server.port: 8081`) | PR #18 |

### 이유를 어디서 가져왔나

- [구현 결정 기록 common.md](../design/decisions/common.md) 1번째 항목 "아무 프로필도 지정하지 않으면 `local` 프로필로 뜬다 (`spring.profiles.default`)": 프로필별 용도, 고른 방법과 고르지 않은 방법, 얻는 것과 잃는 것, 헷갈리는 로그
- 이슈 #17: 프로필 전략을 정하라는 할 일(2차 리뷰 P2-7), "`prod`는 API 문서 이슈에서 Swagger를 끌 때 만든다", payment-service 포트 8081의 이유

이 문서에서 "확인함"은 2026-12-09에 이 컴퓨터에서 order-service를 실제로 띄워 본 결과다 (12장에 명령이 있다).

## 목차

0. 한눈에 보기
1. 프로필이 풀려는 문제: 환경마다 설정이 다르다
2. 프로필이란: 설정 묶음에 붙인 이름표
3. 우리 코드 읽기
4. 설정 파일이 합쳐지는 방식
5. `default`와 `active`: 우리 코드의 핵심
6. 프로필을 지정하는 방법
7. 우리 프로젝트의 프로필 전략과 이유
8. 테스트도 `local`로 뜬다
9. 헷갈리는 시작 로그
10. 서버 시작 과정 어디에서 프로필이 정해지나
11. 지금 쓰지 않는 프로필 기능
12. 직접 해 보기
13. 자주 헷갈리는 점

---

## 0. 한눈에 보기

```mermaid
flowchart TD
    start["./gradlew bootRun"] --> q{"프로필을 지정했나?<br/>(spring.profiles.active)"}
    q -->|"아니오"| def["spring.profiles.default: local<br/>→ local 프로필"]
    q -->|"예: prod"| prod["prod 프로필<br/>(local은 켜지지 않는다)"]
    def --> f1["application.yaml<br/>+ application-local.yaml"]
    prod --> f2["application.yaml<br/>+ application-prod.yaml (아직 없음)"]
    f1 --> ok["DB 주소가 있다 → MySQL에 접속, 서버 뜸"]
    f2 --> fail["DB 주소가 없다 → DataSource 오류로 멈춤"]
```

- `application.yaml`: **항상** 읽는 공통 설정.
- `application-local.yaml`: **`local` 프로필일 때만** 읽는 설정. 지금 DB 주소는 여기에만 있다.
- `spring.profiles.default: local`: "**아무 프로필도 지정하지 않았을 때만** `local`로 쳐라."

---

## 1. 프로필이 풀려는 문제: 환경마다 설정이 다르다

같은 서버 코드가 여러 곳에서 돈다.

| 환경 | 어디서 | DB는 |
|---|---|---|
| 로컬(local) | 내 Mac에서 개발할 때 | Docker로 띄운 MySQL (`localhost:3306`) |
| 테스트 | `./gradlew test`, CI | Testcontainers가 띄운 테스트용 MySQL |
| 운영(prod) | 실제 사용자가 쓰는 서버 | 운영 DB (다른 주소, 다른 계정) |

코드는 같고 **설정 값만 다르다.** DB 주소, 로그를 얼마나 자세히 찍을지, API 문서 화면(Swagger)을 켤지 같은 것들이다.

설정 파일이 하나뿐이면 환경을 옮길 때마다 파일을 고쳐야 한다. 고치다 실수하면 운영 서버가 로컬 DB를 찾거나, 운영에서 개발용 기능이 켜진다.

**프로필(profile)** 은 "환경마다 다른 설정을 **파일로 나눠 두고**, 실행할 때 **이름 하나로 골라 끼우는**" 스프링 기능이다.

---

## 2. 프로필이란: 설정 묶음에 붙인 이름표

- 프로필은 그냥 **이름**이다. `local`, `prod`, `dev` 같은 이름은 스프링이 정한 게 아니라 우리가 붙인다.
- 파일 이름에 그 이름을 넣으면 "그 프로필일 때만 읽는 파일"이 된다.

```
application.yaml            ← 프로필과 상관없이 항상 읽는다 (공통)
application-local.yaml      ← local 프로필이 켜졌을 때만 읽는다
application-prod.yaml       ← prod 프로필이 켜졌을 때만 읽는다 (우리 프로젝트엔 아직 없음)
             └─┬─┘
         프로필 이름
```

규칙은 `application-{프로필 이름}.yaml` 하나다. 하이픈(`-`) 뒤가 프로필 이름이다.

---

## 3. 우리 코드 읽기

### `application.yaml` (항상 읽는 공통 설정)

`order-service/src/main/resources/application.yaml:1-5`

```yaml
spring:
  application:
    name: order-service      # 서버 이름. 로그의 [order-service]가 이 값 (1회차 02-spring-boot-basics.md 10장)
  profiles:
    default: local           # 아무 프로필도 지정하지 않으면 local로 친다 (PR #18)
```

- YAML 들여쓰기는 "안에 들어 있다"는 뜻이다. 4~5줄은 합쳐서 `spring.profiles.default`라는 키 하나다.
- 이 파일에는 DB 주소가 **없다.**

### `application-local.yaml` (local일 때만 읽는 설정)

`order-service/src/main/resources/application-local.yaml:1-7`

```yaml
spring:
  config:
    import: optional:file:../.env[.properties]        # .env 파일도 설정으로 읽어 온다 → 7번 주제
  datasource:
    url: jdbc:mysql://localhost:3306/${MYSQL_DATABASE}?connectionTimeZone=Asia/Seoul   # DB 주소
    username: ${MYSQL_USER}                           # DB 계정 → 7번 주제
    password: ${MYSQL_PASSWORD}
```

- DB 접속 정보(`spring.datasource.*`)가 **이 파일에만** 있다.
- 그래서 `local` 프로필이 켜져야 order-service가 DB에 붙는다. 안 켜지면 1회차에서 본 `Failed to configure a DataSource` 오류로 멈춘다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 8장).
- `localhost:3306`은 Docker Compose로 띄운 MySQL이다 ([05-docker-compose.md](05-docker-compose.md) 5장). 즉 이 파일은 "**내 컴퓨터에서 개발할 때**의 설정"이다.
- `connectionTimeZone=Asia/Seoul`은 8번 주제(시간대)에서 본다.

### payment-service는 프로필을 쓰지 않는다

`payment-service/src/main/resources/application.yaml:5-6`

```yaml
server:
  port: 8081
```

- PR #18에서 payment-service 포트를 8080 → 8081로 바꿨다. 이유는 이슈 #17: "order-service(8080)와 **동시에 띄울 수 있게** 하려는 것이다." 같은 포트 번호를 두 프로그램이 함께 쓸 수 없다 ([05-docker-compose.md](05-docker-compose.md) 5장).
- payment-service는 DB를 쓰지 않아서 환경마다 바꿀 설정이 아직 없다. 그래서 프로필 파일도 없다.

---

## 4. 설정 파일이 합쳐지는 방식

### 순서: 공통 먼저, 프로필 파일이 덮어쓴다

스프링은 두 파일을 **합쳐서** 하나의 설정으로 쓴다.

1. `application.yaml`을 읽는다.
2. 켜진 프로필의 `application-{프로필}.yaml`을 읽는다.
3. **같은 키가 두 파일에 다 있으면 프로필 파일 값이 이긴다.** 한쪽에만 있는 키는 그대로 합쳐진다.

**[설명용]** 우리 파일에는 지금 겹치는 키가 없다. 겹치면 이렇게 된다.

```yaml
# application.yaml
logging.level.root: INFO          # 공통: 보통 수준 로그

# application-local.yaml
logging.level.root: DEBUG         # local에서는 자세한 로그
```

- `local`로 띄우면 `DEBUG`(프로필 파일이 이김), `prod`로 띄우면 `INFO`(prod 파일에 없으니 공통 값).
- 공통 값은 `application.yaml`에, **환경마다 달라지는 값만** 프로필 파일에 두는 게 기본 모양이다.

### 스프링이 설정 파일을 찾는 곳

`local` 프로필로 띄울 때 스프링이 `application-local.*`을 어디서 찾는지 로그로 확인했다 (확인함, 12장의 trace 로그). 이 순서로 찾고, 없는 곳은 건너뛴다(`Skipping missing resource`).

| 위치 | 뜻 | 우리 프로젝트 |
|---|---|---|
| `classpath:/`, `classpath:/config/` | 클래스패스(실행할 때 클래스와 리소스를 찾는 경로 목록) 맨 위. `src/main/resources`에 둔 파일이 빌드되면 여기로 간다 ([01-gradle.md](01-gradle.md)) | **여기서 찾았다**: `Loaded resource class path resource [application-local.yaml]` |
| `file:./`, `file:./config/` | 서버를 **실행한 폴더**와 그 아래 `config` 폴더 | 없음 |

- 위치마다 확장자 `.yaml`, `.yml`, `.xml`, `.properties`를 다 찾아본다 (로그에 찍힌 순서). 우리는 `.yaml`을 쓴다(CLAUDE.md 기술 스택).
- 실행한 폴더 쪽(`file:./`) 파일이 클래스패스 쪽보다 **우선**한다. jar를 다시 빌드하지 않고 운영 서버에서 설정만 바꿔 끼울 때 쓰는 자리다. 우리는 아직 쓰지 않는다.

---

## 5. `default`와 `active`: 우리 코드의 핵심

프로필을 정하는 설정 키는 두 개다.

| 키 | 뜻 | 비유 |
|---|---|---|
| `spring.profiles.active` | **이 프로필을 켜라.** 실행할 때 지정한다 | 주문한 메뉴 |
| `spring.profiles.default` | **아무것도 지정하지 않았을 때만** 이 프로필로 쳐라 | "주문 안 하면 기본 메뉴" |

`default`는 `active`가 **비어 있을 때만** 쓰인다. `active`를 하나라도 지정하면 `default`는 **아예 무시된다.**

### 직접 띄워서 확인한 결과 (2026-12-09)

| 실행 | 스프링이 정한 프로필 (trace 로그) | 읽은 파일 | 결과 |
|---|---|---|---|
| 아무것도 지정 안 함 | `Setting default profiles: [local]`, `Setting active profiles: []` | `application.yaml` + `application-local.yaml` | `HikariPool-1 - Start completed.` → DB 접속 성공, `Started OrderServiceApplication` |
| `--spring.profiles.active=prod` | `Setting default profiles: [local]`, `Setting active profiles: [prod]` | `application.yaml`만 (`application-prod.yaml`은 없다) | `APPLICATION FAILED TO START`, `Failed to configure a DataSource` |

두 번째 결과가 중요하다.
- `default`는 여전히 `[local]`로 **적혀 있지만**, `active`가 `[prod]`라서 `local`은 **켜지지 않았다.** 그래서 `application-local.yaml`의 DB 주소를 못 읽고 멈췄다.
- common.md의 표현 그대로다: "이름 그대로 '지정이 없을 때만' 쓰는 값이라, `prod`를 지정하면 `local`은 아예 켜지지 않는다."
- 이때 스프링 부트가 친절한 안내도 붙여 준다 (확인함): `If you have database settings to be loaded from a particular profile you may need to activate it (the profiles prod are currently active).` 뜻: "DB 설정이 어떤 프로필 파일에 있다면, 그 프로필을 켜야 할 수도 있다. 지금 켜진 프로필은 prod다."

---

## 6. 프로필을 지정하는 방법

`spring.profiles.active`는 설정 키라서, 설정 값을 넣는 여러 방법으로 줄 수 있다.

| 방법 | 모양 | 언제 |
|---|---|---|
| 실행 인자 | `./gradlew bootRun --args='--spring.profiles.active=prod'` | 한 번만 다르게 띄워 볼 때 (12장에서 이렇게 확인했다) |
| 운영체제 환경 변수 | `SPRING_PROFILES_ACTIVE=prod` | 운영 배포. common.md: "운영 배포. `SPRING_PROFILES_ACTIVE=prod`로 **반드시 지정한다**" |
| IntelliJ 실행 설정 | Run/Debug Configurations의 Program arguments(실행 인자)나 Environment variables(환경 변수)에 위와 같은 값 | IntelliJ ▶로 띄울 때 |
| 설정 파일 | `application.yaml`에 `spring.profiles.active: local` | 우리는 **쓰지 않았다** (7장) |

- 환경 변수 이름 바꾸는 규칙: 설정 키를 **대문자**로, `.`을 `_`로 바꾼다. `spring.profiles.active` → `SPRING_PROFILES_ACTIVE`. 환경 변수 이름에는 보통 `.`을 쓸 수 없어서 스프링이 이렇게 맞춰 읽는다.
- 여러 개를 켤 수도 있다: `--spring.profiles.active=prod,debug`처럼 쉼표로.
- 실행 인자 > 환경 변수 > 설정 파일 순으로 이긴다. 이 우선순위는 7번 주제에서 자세히 본다.

---

## 7. 우리 프로젝트의 프로필 전략과 이유

근거: [common.md](../design/decisions/common.md) 1번째 항목.

### 고민한 것

"프로필을 아무것도 지정하지 않고 `./gradlew bootRun`이나 IntelliJ ▶로 실행하면 어떤 설정으로 떠야 하나? DB 주소는 `application-local.yaml`에만 있어서, 이 파일을 읽지 않으면 DataSource 오류로 멈춘다." (2차 리뷰 P2-7)

### 프로필마다 쓰는 때

| 프로필 | 언제 | 설정 |
|---|---|---|
| `local` | 개발자 컴퓨터에서 실행할 때. **아무것도 지정하지 않으면 이것** | `application-local.yaml`: Docker Compose의 MySQL 주소, `.env`에서 읽는 계정 |
| test (따로 만들지 않음) | `./gradlew test` | 기본 프로필(`local`)로 뜨지만, DB 접속 정보는 Testcontainers의 `@ServiceConnection`이 덮어쓴다 (8장) |
| `prod` | 운영 배포. `SPRING_PROFILES_ACTIVE=prod`로 반드시 지정 | **아직 없음.** 이슈 #17: "API 문서 이슈에서 Swagger를 끌 때 만든다" |

### 고른 방법과 고르지 않은 방법

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| 기본을 `local`로 (`spring.profiles.default: local`) | `./gradlew bootRun`이나 IntelliJ ▶만으로 local로 뜬다. "지정이 없을 때만" 쓰는 값이라, `prod`를 지정하면 `local`은 아예 켜지지 않는다 | 운영에서 `prod` 지정을 깜빡하면 local 설정으로 뜬다. 테스트도 local 설정을 읽는다 | **O** |
| 기본 없음 (실행할 때마다 지정) | 어떤 환경인지 항상 명시하니 다른 환경 설정이 섞이지 않는다 | 매번 `--args='--spring.profiles.active=local'`이나 IntelliJ 설정이 필요하다. 깜빡하면 DataSource 오류로 멈춘다 | X |
| `application.yaml`에 `spring.profiles.active: local` | 국내 예제에 흔하다. 효과는 첫 번째와 거의 같다 | "지정이 없을 때만 쓰는 값"이라는 뜻이 이름에 드러나지 않는다 | X |

세 번째가 왜 "효과는 거의 같은지": 설정 파일의 `active`도 실행 인자나 환경 변수로 다시 지정하면 그쪽이 이긴다(6장 우선순위). 그래서 동작은 비슷하지만, 코드를 읽는 사람에게 `active: local`은 "항상 local"처럼 읽히고, `default: local`은 "**기본값**이 local"로 읽힌다. common.md는 이 **이름이 드러내는 뜻**을 보고 `default`를 골랐다.

### 얻는 것 / 잃는 것 (common.md)

- **얻는 것:** 레포를 처음 받은 사람도 `.env` 만들기 → `docker compose up -d` → `./gradlew bootRun`만으로 서버를 띄운다.
- **잃는 것:** 운영 배포에서 `SPRING_PROFILES_ACTIVE=prod`를 빠뜨리면 local 설정으로 뜬다. 지금은 localhost의 DB를 못 찾아 바로 멈추지만, local에 Swagger 켜기 같은 설정이 늘면 위험해진다.
  - 풀어 쓰면: 운영 서버에는 `localhost:3306`에 MySQL이 없으니 지금은 **바로 멈춰서 실수를 바로 안다.** 하지만 나중에 local 파일에 "API 문서 화면 켜기" 같은 설정이 들어가면, 운영 서버가 **멈추지 않고** 그 설정을 단 채 떠 버릴 수 있다. 조용히 틀리는 쪽이 더 위험하다.
- **잃는 것:** 테스트도 local 프로필로 떠서 `application-local.yaml`을 읽는다 (8장).

### 다시 볼 때 (common.md)

- `prod` 프로필과 배포를 만들 때: 배포 설정에서 `prod` 지정이 빠지지 않는지 확인한다.
- local 설정 중 테스트에 섞이면 안 되는 값이 생길 때: 그때 test 프로필 도입을 검토한다.

---

## 8. 테스트도 `local`로 뜬다

`@SpringBootTest` 테스트(`OrderServiceApplicationTests`, `TimeZoneIntegrationTest`)도 서버를 띄우는 것과 같은 과정을 거친다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 11장). 테스트에서 프로필을 따로 지정하지 않았으니 **`default: local`이 적용된다.**

그러면 테스트도 Docker Compose의 MySQL(`localhost:3306`)에 붙을까? **아니다.**

```
application-local.yaml        spring.datasource.url = jdbc:mysql://localhost:3306/...
        ↓ 덮어쓰기
@ServiceConnection            spring.datasource 접속 정보 = Testcontainers가 띄운 MySQL의 주소·계정
```

- `TestcontainersConfiguration`의 `@ServiceConnection`이 테스트용 MySQL 컨테이너의 접속 정보를 스프링에 넘기고, 이 값이 **DB 접속 정보만** 덮어쓴다 (common.md: "DB 접속 정보는 Testcontainers의 `@ServiceConnection`이 테스트용 MySQL로 덮어쓴다").
- 그래서 지금은 test 프로필을 따로 만들 필요가 없었다.
- 대신 **DB 접속 정보가 아닌 local 설정**(로그 레벨 같은 것)이 생기면 테스트에도 그대로 섞인다. common.md의 "잃는 것"이고, 그때 test 프로필을 검토한다(7장 "다시 볼 때").

---

## 9. 헷갈리는 시작 로그

프로필 없이 띄우면 시작 로그 맨 앞에 이 줄이 찍힌다 (확인함, Spring Boot 4.2.0).

```
INFO ... c.m.o.OrderServiceApplication : No active profile set, falling back to 1 default profile: "default"
```

글자 그대로 읽으면 "켜진 프로필이 없어서 `default`라는 이름의 기본 프로필로 간다" → `local`이 **안 켜진 것처럼** 보인다.

하지만 **`local`은 적용됐다.** 증거 두 가지 (확인함):
1. 설정 처리 trace 로그: `Setting default profiles: [local]`, 그리고 `Loaded resource class path resource [application-local.yaml]`
2. DB 주소는 `application-local.yaml`에만 있는데, `HikariPool-1 - Start completed.`(DB 연결 통로가 준비됨)까지 갔다.

반면 `prod`를 지정하면 첫 줄이 `The following 1 profile is active: "prod"`로 정확히 찍힌다 (확인함).

common.md의 결론: "프로필 확인은 이 로그 문구 대신 **`HikariPool-1 - Start completed.`** 로 한다."

> 왜 이 문구가 `"default"`로 찍히는지는 common.md에도 적혀 있지 않다. 이 문서도 이유를 추측하지 않는다. "이 줄은 `default` 설정을 반영하지 않으니 믿지 말고, DB 연결 로그로 확인한다"까지만 기억한다.

---

## 10. 서버 시작 과정 어디에서 프로필이 정해지나

1회차의 서버 시작 과정([02-spring-boot-basics.md](02-spring-boot-basics.md) 12장)에 프로필 단계를 끼우면 이렇다.

```
SpringApplication.run(...)
  ├─ ① 설정 값 모으기 (Environment 준비)
  │     ├─ 실행 인자, 환경 변수 읽기
  │     ├─ application.yaml 읽기               → spring.profiles.default: local 발견
  │     ├─ 프로필 결정                         → active가 비었으니 local   ← 이 문서
  │     ├─ application-local.yaml 읽기          ← 이 문서
  │     └─ (그 안의 spring.config.import) .env 읽기   ← 7번 주제
  ├─ ② ApplicationContext(IoC 컨테이너)를 만든다
  ├─ ③ 컴포넌트 스캔
  ├─ ④ 자동 설정
  ├─ ⑤ 빈 만들기 → DataSource 빈이 spring.datasource.url을 꺼내 쓴다
  └─ ...
```

- **Environment**: 스프링이 실행 인자, 환경 변수, 설정 파일에서 모은 **모든 설정 값을 한곳에 모아 두는 객체**다. 빈들은 여기서 값을 꺼내 쓴다.
- 프로필은 **빈을 만들기 전에**(①) 정해진다. 그래서 ⑤에서 DataSource가 만들어질 때는 이미 `local` 파일의 DB 주소가 Environment에 들어 있다.
- `prod`일 때는 ①에서 `local` 파일을 건너뛰니, ⑤에서 주소가 없어 실패한다 (5장 결과).

---

## 11. 지금 쓰지 않는 프로필 기능

인터넷 예제에 자주 나와서 이름만 알아 둔다. **우리 코드에는 없다.**

| 기능 | 하는 일 |
|---|---|
| `@Profile("local")` | 클래스나 `@Bean` 메서드에 붙여서, **그 프로필일 때만 빈을 만든다.** 설정 값이 아니라 빈 자체를 켜고 끌 때 쓴다 |
| `spring.profiles.group` | 프로필 여러 개를 이름 하나로 묶는다 (예: `prod`를 켜면 `prod-db`, `prod-log`도 켜기) |
| `application.yaml` 안에서 `---`로 나누기 | 파일 하나 안에 여러 프로필 설정을 `---` 구분선으로 나눠 적는 방법. 우리는 **파일을 나누는 방법**을 쓴다 |

---

## 12. 직접 해 보기

order-service 폴더에서 실행한다. Docker의 MySQL이 `healthy`여야 한다 ([05-docker-compose.md](05-docker-compose.md) 10장).

### 기본(local)으로 띄우고 프로필 결정 과정 보기

```bash
./gradlew bootRun --args='--spring.main.web-application-type=none --logging.level.org.springframework.boot.context.config=trace'
```

- `--args='...'`: 작은따옴표 안의 값을 `main`의 `args`로 넘긴다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 7장). 값 두 개를 띄어쓰기로 나눠 넣었다.
- `--spring.main.web-application-type=none`: 웹 서버(톰캣)를 **띄우지 않는다.** 그러면 서버가 요청을 기다리지 않고, 시작이 끝나면 스스로 종료한다. 확인만 하고 끝내려고 붙였다. 빼면 평소처럼 8080에서 계속 떠 있다(`Ctrl + C`로 끈다).
- `--logging.level.org.springframework.boot.context.config=trace`: 설정 파일을 읽는 스프링 부트 코드(`org.springframework.boot.context.config` 패키지)의 로그를 **가장 자세한 수준(trace)** 으로 찍는다. 프로필 결정과 파일 읽기 과정이 보인다.
- 결과 (2026-12-09 확인): 로그에서 아래 줄들을 찾는다.
  ```
  ... Setting default profiles: [local]
  ... Setting active profiles: []
  ... HikariPool-1 - Start completed.
  ... Started OrderServiceApplication in 1.023 seconds
  BUILD SUCCESSFUL
  ```
- 로그가 길다. 찾을 때는 터미널의 찾기(`Cmd + F`)로 `profiles`를 검색한다.

### prod로 띄워서 local이 꺼지는 것 보기

```bash
./gradlew bootRun --args='--spring.main.web-application-type=none --spring.profiles.active=prod'
```

- `--spring.profiles.active=prod`: prod 프로필을 켠다 (6장 "실행 인자").
- 결과 (2026-12-09 확인): `The following 1 profile is active: "prod"` → `APPLICATION FAILED TO START` → `Failed to configure a DataSource` → 마지막에 `BUILD FAILED`. **정상적인 실패다.** `application-prod.yaml`이 아직 없어서 DB 주소를 줄 곳이 없다.

---

## 13. 자주 헷갈리는 점

- **`default`와 `active`.** → `active`는 "켜라", `default`는 "아무것도 안 켰을 때만". `active`를 지정하면 `default`는 무시된다 (5장).
- **시작 로그에 `"default"`가 찍히는데 local이 안 켜진 건가?** → 켜졌다. Spring Boot 4.2.0의 이 로그 문구는 믿지 말고 `HikariPool-1 - Start completed.`로 확인한다 (9장).
- **프로필 파일 이름에 오타가 나면?** → 스프링은 없는 파일을 오류 없이 **건너뛴다** (`Skipping missing resource`, 4장). 예를 들어 `application-locla.yaml`로 저장하면 오류 메시지 없이 그 파일을 안 읽고, DB 주소가 없어 DataSource 오류로 멈춘다. DataSource 오류가 나면 "프로필이 켜졌나, 파일 이름이 맞나"부터 본다.
- **운영에서 `prod`를 깜빡하면?** → local 설정으로 뜬다. 지금은 DB를 못 찾아 멈추지만, local 설정이 늘면 멈추지 않고 잘못 뜰 수 있다 (7장 "잃는 것").
- **Docker Compose의 `profiles`와 같은 건가?** → 아니다. 이름만 같다. Compose의 `profiles`는 "어떤 **컨테이너**를 띄울지" 고르는 기능이다 ([05-docker-compose.md](05-docker-compose.md) 10장). 스프링 프로필은 "어떤 **설정 파일**을 읽을지" 고르는 기능이다.
- **payment-service 포트를 왜 바꿨나?** → 프로필과는 관계없다. 두 서버를 동시에 띄우려고 8081로 바꿨다 (3장, 이슈 #17).
