# 스프링 프로필 질문과 답변

- 날짜: 2026-12-09 (질문 시간), 2026-12-10 (질문 시간을 다시 열어 Q1~Q3, 같은 날 질문끝)
- 주제 문서: [06-spring-profiles.md](06-spring-profiles.md)
- 기준: `main` (PR #18 머지 커밋 `e80e4ff`)
- 메서드와 클래스 이름은 Spring Boot 4.2.0 jar 안의 `.class` 파일을 `javap`(클래스 파일 내용을 보여 주는 JDK 도구)로 열어 확인했다. 로그 시각은 본문 12장 명령으로 2026-12-09에 띄운 실제 로그다.

## 본문 반영 후보

| 질문 | 상태 |
|---|---|
| Q1. 10장(서버 시작 과정 어디에서 프로필이 정해지나)을 더 자세히 | 본문에 반영하지 않음. 답은 이 문서에 남긴다 (사용자 결정, 2026-12-10) |
| Q2. 컴포넌트 스캔 → 자동 설정 → 빈 생성이 무슨 뜻인가 | 위와 같음 |
| Q3. `@Component`는 빈이 아니고 `@Configuration` 안의 `@Bean`만 빈인가 | 위와 같음. 2번 주제 내용이라 [02-spring-boot-basics-qna.md](02-spring-boot-basics-qna.md)에도 이 질문으로 가는 연결을 남겼다 |

- 2026-12-10 사용자 결정: **질문과 답은 모두 qna 문서에 남기고, 주제 문서 본문은 바꾸지 않는다.** (한때 Q1~Q3을 본문 10장에 넣었다가 같은 날 되돌렸다.)

---

## Q1. 10장을 조금만 더 자세히 설명해 줄래 (2026-12-10)

### `SpringApplication.run` 안의 실제 순서

`main()`의 `SpringApplication.run(...)` 한 줄은 안에서 아래 메서드를 **이 순서대로** 부른다. 1회차의 서버 시작 과정([02-spring-boot-basics.md](02-spring-boot-basics.md) 12장)을 실제 메서드 이름으로 다시 쓴 것이다.

| 순서 | 메서드 | 하는 일 | 우리 로그 |
|---|---|---|---|
| ① | `prepareEnvironment` | **설정 값을 모으고 프로필을 정한다.** 실행 인자, 환경 변수, `application.yaml`, `application-local.yaml`, `.env` | 설정 처리 trace 로그 (찍히는 시점은 아래 "그래서 알 수 있는 것") |
| ② | `printBanner` | 시작할 때 보이는 스프링 로고 | |
| ③ | `createApplicationContext` | 빈을 담을 **그릇**(ApplicationContext, IoC 컨테이너)을 만든다. 아직 빈은 하나도 없다 | |
| ④ | `prepareContext` | ①의 설정 값을 그릇에 연결하고 시작 로그를 찍는다 | `20:47:57.199` `No active profile set ...` (본문 9장) |
| ⑤ | `refreshContext` | 컴포넌트 스캔 → 자동 설정 → **빈 생성** → (웹 서버라면) 톰캣 시작 (Q2) | `57.474` `HikariPool-1 - Starting...`, `57.585` `HikariPool-1 - Start completed.` |
| ⑥ | `afterRefresh`, `callRunners` | 시작이 끝난 뒤 처리 | `58.081` `Started OrderServiceApplication` |

**핵심: 프로필은 ①에서 정해지고, 빈은 ⑤에서 만들어진다.** DataSource 빈이 만들어질 때는 `local` 파일의 DB 주소가 이미 모여 있다.

### ① 안: 설정 파일을 두 번에 나눠 읽는다

닭과 달걀 문제가 있다. `application-local.yaml`을 읽으려면 먼저 "프로필이 `local`"임을 알아야 하는데, 그 정보(`spring.profiles.default: local`)는 `application.yaml` **안에** 있다. 그래서 스프링 부트는 설정 파일을 두 단계로 읽는다. 단계 이름은 본문 12장 trace 로그에 찍힌 그대로다.

```
[1단계] BEFORE_PROFILE_ACTIVATION  (프로필을 정하기 전)
   application.yaml 읽기  →  spring.profiles.default: local 발견
        ↓
[프로필 결정]  Setting default profiles: [local]
              Setting active profiles: []      ← 지정한 게 없으니 local
        ↓
[2단계] AFTER_PROFILE_ACTIVATION  (프로필을 정한 뒤)
   application-local.yaml 읽기
     └ 그 안의 spring.config.import → ../.env 읽기   (7번 주제)
```

`prod`로 띄우면 프로필 결정이 `active: [prod]`로 끝나고, 2단계에서 `application-prod.yaml`을 찾지만 없어서 아무것도 읽지 않는다 (본문 5장).

### 모은 값이 있는 곳: Environment

①이 끝나면 모든 설정 값은 **Environment** 객체 하나에 들어 있다. Environment는 값을 **출처별로 나눠 우선순위 순서대로 쌓아 둔 목록**이다.

```
[설명용]  Environment
  1. 실행 인자          (--spring.profiles.active=prod 같은 것)
  2. 운영체제 환경 변수   (SPRING_PROFILES_ACTIVE 같은 것)
  3. 설정 파일들         (application-local.yaml, .env, application.yaml)
```

값을 찾을 때 위에서부터 보고 **처음 찾은 값**을 쓴다. 그래서 실행 인자가 설정 파일을 이긴다(본문 6장). 설정 파일들끼리의 정확한 순서는 7번 주제에서 본다.

### ⑤에서 DataSource가 값을 꺼내는 방법

jar 안에서 확인한 클래스 (`spring-boot-jdbc-4.2.0.jar`):
- **`DataSourceAutoConfiguration`**: DataSource(DB 연결 통로) 빈을 만드는 자동 설정.
- **`DataSourceProperties`**: `@ConfigurationProperties`가 붙어 있고 접두사가 `spring.datasource`다. 뜻: "Environment에서 `spring.datasource.`로 시작하는 값을 꺼내 이름이 같은 필드에 넣어라." `spring.datasource.url` → `url` 필드, `spring.datasource.username` → `username` 필드. 설정 값을 객체 필드에 옮겨 담는 것을 **바인딩**이라고 한다.
- `prod`로 띄우면 `url`이 비어 있어서 이 클래스의 `determineDriverClassName` 메서드가 실패한다. 본문 5장의 `Failed to determine a suitable driver class` 문구가 이 클래스 안에 그대로 들어 있다.

> Boot 4 주의: 이 클래스들의 패키지는 `org.springframework.boot.jdbc.autoconfigure`다. Boot 3 기준 인터넷 글에는 `org.springframework.boot.autoconfigure.jdbc`로 나온다.

### 그래서 알 수 있는 것

- **프로필은 실행 중에 바꿀 수 없다.** ①에서 한 번 정해지고 그 값으로 ⑤의 빈이 만들어진다. 바꾸려면 다시 시작한다.
- **오류가 보이는 곳과 원인이 있는 곳이 다르다.** 프로필을 안 켰거나 파일 이름에 오타가 나면 오류는 ⑤(빈 생성)에서 DataSource 오류로 보이지만, 원인은 ①에 있다. DataSource 오류가 나면 "프로필이 켜졌나, 파일 이름이 맞나"부터 본다 (본문 13장).
- **로그 순서를 그대로 믿지 않는다.** 본문 12장의 설정 처리 trace 로그는 `No active profile set ...` 줄(④)보다 **뒤에** 찍히지만, 실제 처리는 ①에서 했다. ① 때는 로그 시스템이 아직 준비되지 않아서, 스프링 부트가 로그를 모아 뒀다가 ④가 끝날 때 한꺼번에 찍는다. 근거(jar에서 확인): `EnvironmentPostProcessorApplicationListener`가 `DeferredLogs`(나중에 찍을 로그 모음)를 갖고 있고, `ApplicationPreparedEvent`(④가 끝났다는 신호) 때 내보낸다.

---

## Q2. 컴포넌트를 스캔하고 자동 설정 후 빈을 생성한다는 게 무슨 말인가 (2026-12-10)

> 원래 질문: "컴포넌트를 스캔하고 자동설정 후 빈을 생성한다는게 무슨 말임 컴포넌트를 스캔한다는게 스프링이 관리할 클래스들을 살펴보고 거기에 선언되어있는 빈들을 생성한다는거임?"

**절반은 맞다.** 스캔하는 순간 바로 만드는 게 아니라, 먼저 "만들 빈의 **설계도 목록**"을 다 모으고, 목록이 완성된 **다음에** 한꺼번에 만든다.

```
⑤ refreshContext
  ├─ (가) 컴포넌트 스캔   → 내 클래스 중 빈으로 만들 것을 찾아 설계도 목록에 적는다
  ├─ (나) 자동 설정       → 스프링 부트가 준비한 설계도 중 조건에 맞는 것만 목록에 더한다
  └─ (다) 빈 생성         → 완성된 목록을 보고 실제로 new 하고, 생성자 주입으로 연결한다
```

- **설계도**(빈 정의, BeanDefinition): "어떤 클래스로, 어떤 이름으로, 무엇을 넣어서 만들지" 적어 둔 메모. 아직 객체가 아니다. 건물로 치면 (가)(나)는 설계도 모으기, (다)가 공사다.
- **(가) 컴포넌트 스캔:** 시작 클래스 패키지 `com.minishop.orderservice`와 그 아래에서 `@Component`가 붙은 클래스를 찾는다. `@Controller`, `@RestController`, `@Service`, `@Repository`, `@Configuration`도 안에 `@Component`를 품고 있어서 함께 찾아진다 (02 문서 4장).
  - `@Component` 계열 클래스 → **그 클래스 자신**이 목록에 올라간다.
  - `@Configuration` 클래스 → **자신 + 안의 `@Bean` 메서드마다 하나씩** 올라간다 (02 문서 5장). 질문의 "거기에 선언된 빈"은 이 경우다.
  - 지금 우리 코드에서 스캔이 찾는 것은 `OrderServiceApplication` 하나뿐이다 (`@SpringBootApplication` 안의 `@Configuration`). 테스트의 `TestcontainersConfiguration`은 스캔이 아니라 테스트 클래스의 `@Import`로 들어온다.
- **(나) 자동 설정:** `DataSourceAutoConfiguration` 같은 스프링 부트의 설정 클래스 중 조건(`@ConditionalOnClass`, `@ConditionalOnMissingBean`)을 통과한 것만 목록에 더한다 (02 문서 8장). 우리 order-service는 JPA 스타터와 MySQL 드라이버가 있어서 DataSource 설계도가 올라간다.
- **(다) 빈 생성:** 목록을 보고 만든다. DataSource 빈을 만들 때 꺼내 쓰는 `spring.datasource.url`은 ①(`prepareEnvironment`)에서 `local` 프로필로 모아 둔 값이다 (Q1).

목록을 먼저 다 모으는 이유는 두 가지다.
1. **조건 판단에 목록이 필요하다.** `@ConditionalOnMissingBean`은 "개발자가 이미 만들었나?"를 봐야 해서, 내 설계도(가)를 먼저 다 올린 뒤 자동 설정(나)을 판단한다. 02 문서 8장의 "내가 만든 빈이 항상 이긴다"가 이 순서 덕분이다.
2. **만드는 순서를 정하려면 전체를 알아야 한다.** **[설명용]**

   ```java
   @Service
   @RequiredArgsConstructor
   public class ProductService {
       private final ProductRepository productRepository;   // 이게 있어야 ProductService를 만들 수 있다
   }
   ```

   Repository를 먼저 만들어야 Service를 `new` 할 수 있다. 목록이 다 있으니 스프링이 순서를 정한다. 목록에 없는 빈을 달라고 하면 (다)에서 오류로 서버가 멈춘다 (02 문서 3장 "서버가 뜰 때 바로 알 수 있다").

> 스프링 내부 이름(참고): (가)(나)는 `ConfigurationClassPostProcessor`, (다)는 `refresh()` 끝부분의 `finishBeanFactoryInitialization`에서 일어난다. 프록시와 AOP 주제에서 다시 만난다.

---

## Q3. 컴포넌트 어노테이션은 빈이 아니고, 컨피그레이션 안의 빈 어노테이션만 빈인가 (2026-12-10)

> 원래 질문: "컴포넌트 어노테이션은 빈이 아닌거고 컨피그래이션안에 빈 어노테이션만 빈인거니?"

**아니다. 둘 다 빈이다.** 차이는 빈이냐 아니냐가 아니라 **객체를 누가 `new` 하느냐**다.

- **빈(bean)**: 스프링 컨테이너가 만들어서 들고 있다가 필요한 곳에 넣어 주는 **객체**. 개념의 이름이다.
- **`@Bean`**: 빈을 등록하는 **방법 하나**에 붙이는 어노테이션. 이름이 같아서 "`@Bean`이 붙은 것만 빈"처럼 들린다.

| | `@Component` 계열 | `@Configuration` 안의 `@Bean` 메서드 |
|---|---|---|
| 붙이는 곳 | **클래스** | **메서드** |
| 빈이 되는 것 | 그 클래스의 객체 | 그 메서드가 **돌려주는(return) 객체** |
| `new`는 누가 | **스프링이** 생성자를 불러서 | **내가** 메서드 안에서 직접 `new` 해서 돌려주고, 스프링은 받아서 등록 |
| 언제 | **내가 만든 클래스** (`ProductService` 등) | **남이 만든 클래스**라 소스에 `@Component`를 못 붙일 때, 또는 만들 때 설정이 필요할 때 (`MySQLContainer`, `RestClient`) |

(02 문서 5장 끝의 "빈 등록 방법" 표와 같은 내용이다.)

우리 코드 `TestcontainersConfiguration.java`에 둘 다 있다.

```java
@TestConfiguration(proxyBeanMethods = false)     // (A) 이 클래스 자신도 빈
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    MySQLContainer mysqlContainer() {            // (B) 이 메서드가 돌려주는 MySQLContainer 객체가 빈
        return new MySQLContainer(DockerImageName.parse("mysql:8.4"))   // 내가 직접 new
                .withCommand(...);
    }
}
```

- **(A)** `@TestConfiguration`은 `@Configuration`의 테스트용 버전이고, `@Configuration`은 안에 `@Component`를 품고 있다. 그래서 이 클래스 자신도 빈이다.
- **(B)** `mysqlContainer()`가 돌려주는 `MySQLContainer` 객체도 빈이다. 빈 이름은 메서드 이름 `mysqlContainer`. `MySQLContainer`는 Testcontainers 라이브러리 클래스라 우리가 소스에 `@Component`를 붙일 수 없어서 `@Bean` 방식을 썼다.
- 시작 클래스 `OrderServiceApplication`도 `@SpringBootApplication` → `@Configuration` → `@Component`로 이어져서 빈이다.
- Q2와 이어서: 스캔하면 `@Component` 클래스는 **자신이**, `@Configuration` 클래스는 **자신 + `@Bean` 메서드마다 하나씩** 빈 목록에 올라간다. "거기에 선언된 빈"은 `@Configuration` 안의 `@Bean`이고, `@Component` 클래스는 **그 자체가** 빈이다.

---

## 다음에 이어 갈 것

- 질문 시간에 나오지 않아 이해했는지 확인하지 못한 두 가지는 다음에 코드로 다시 짚는다.
  - **`default`와 `active`의 차이** (본문 5장): `active`를 지정하면 `default`는 무시된다. `prod` 프로필을 만드는 이슈(API 문서 이슈에서 Swagger를 끌 때)가 오면 그 코드로 다시 본다.
  - **테스트도 `local`로 뜨지만 DB 접속 정보는 `@ServiceConnection`이 덮어쓴다** (본문 8장): test 프로필을 도입하는 때가 오면 다시 본다 ([common.md](../design/decisions/common.md) 1번째 항목 "다시 볼 때").
- Q3(`@Component`와 `@Bean`)은 1단계 코드(`@Service`, `@Bean RestClient`)가 머지되면 실제 코드로 다시 짚는다.
- 시작 로그 `No active profile set, falling back to 1 default profile: "default"`가 Spring Boot 4.2.0에서 왜 이렇게 찍히는지는 기록에 없다 (본문 9장). Spring Boot 버전을 올리는 Dependabot PR이 머지되면, 같은 명령(본문 12장)으로 로그가 바뀌었는지 다시 확인한다.
- `application-local.yaml`의 `spring.config.import`와 `${MYSQL_USER}`가 값을 읽는 방법은 7번 주제(`07-env-config-import.md`)에서 이어서 다룬다.
