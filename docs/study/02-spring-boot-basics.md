# 스프링과 스프링 부트 기초: 서버 한 대가 뜨기까지

- 기준: `main` (PR #14 머지 시점). Spring Boot 4.2.0, Java 21
- 앞 주제: [01-gradle.md](01-gradle.md) (컴파일, 클래스패스, 스타터 의존성)
- 이번 주제에서 빼는 것: 프록시와 AOP(`@Transactional`의 원리), JPA 원리. 관련 코드가 머지되면 따로 다룬다 ([progress.md](progress.md)).

### 이 문서가 다루는 실제 코드

| 파일 | 줄 | 언제 들어왔나 |
|---|---|---|
| `order-service/src/main/java/com/minishop/orderservice/OrderServiceApplication.java` | 1~13 (전체) | 프로젝트 생성 커밋 `e969ec5` |
| `order-service/build.gradle` | 22~28 (스타터와 드라이버) | 커밋 `e969ec5` |
| `payment-service/build.gradle` | 22~23 (스타터) | 커밋 `e969ec5` |
| `order-service/src/main/resources/application.yaml` | 1~3 (전체) | 커밋 `e969ec5` |
| `order-service/src/test/java/com/minishop/orderservice/OrderServiceApplicationTests.java` | 7~13 | 커밋 `e969ec5` |
| `order-service/src/test/java/com/minishop/orderservice/TestcontainersConfiguration.java` | 9~17 | 커밋 `e969ec5` |

모두 프로젝트를 만들 때 생성 도구(Spring Initializr 같은 프로젝트 생성기)가 넣은 뼈대다. PR을 거친 기능 코드는 아직 없다.

"왜 이렇게 정했나"의 근거: [ADR-0001](../design/adr/0001-code-conventions.md) 5장(생성자 주입), [ADR-0007](../design/adr/0007-tech-stack.md) 2장(Spring Boot 4).

> **PR #18 이후 바뀐 사실 (2026-12-09 덧붙임).** 이 문서는 PR #14 시점에 썼다. PR #18(이슈 #17)로 아래가 바뀌었다. 본문의 그때 기록은 그대로 두고, 해당 장에 "PR #18 이후" 안내를 붙였다.
> - order-service는 이제 `bootRun`으로 **뜬다.** 프로필을 지정하지 않으면 `local` 프로필로 떠서 `application-local.yaml`의 DB 주소로 Docker의 MySQL에 접속한다 ([06-spring-profiles.md](06-spring-profiles.md)). 단, Docker로 MySQL을 먼저 띄워야 한다 ([05-docker-compose.md](05-docker-compose.md)).
> - payment-service 포트는 8080 → **8081** (`payment-service/src/main/resources/application.yaml:5-6`).
> - 테스트용 MySQL은 `mysql:latest` → **`mysql:8.4`** (`TestcontainersConfiguration.java:15`).

ADR-0001에서 옮긴 **예시 코드**(`ProductService` 등)는 아직 머지되지 않은 **예정 코드**다. 개념 설명용으로만 쓴다.

## 목차

0. 먼저 알아야 할 Java 6가지
1. 스프링이 없으면: 객체를 직접 만들고 연결하기
2. IoC 컨테이너와 빈: 스프링이 객체를 대신 만든다
3. DI(의존성 주입): 필요한 객체를 넣어 준다
4. 컴포넌트 스캔: 어떤 클래스를 빈으로 만들지 찾기
5. `@Configuration`과 `@Bean`: 내가 못 고치는 클래스를 빈으로
6. 스프링과 스프링 부트는 무엇이 다른가
7. `@SpringBootApplication`과 `main`: 서버가 뜨는 출발점
8. 자동 설정: 스프링 부트가 빈을 알아서 만드는 원리
9. 스타터: 의존성 묶음
10. `application.yaml`: 설정 값
11. `@SpringBootTest`: 서버가 뜨는지 확인하는 테스트
12. 한 장으로 보는 서버 시작 과정
13. 직접 해 보기
14. 자주 헷갈리는 점

---

## 0. 먼저 알아야 할 Java 6가지

스프링은 Java의 이 기능들 위에 서 있다. 하나씩 짧게 본다.

### ① 클래스와 객체, `new`

- **클래스**: 붕어빵 틀. 어떤 데이터(필드)와 기능(메서드)을 가질지 적은 설계도.
- **객체(인스턴스)**: 틀로 찍어 낸 붕어빵. 실제로 메모리에 만들어진 것.
- `new`: 틀로 객체를 하나 찍어 내는 키워드.

```java
public class Calculator {                 // 클래스 (설계도)
    public int add(int a, int b) {        // 메서드 (기능)
        return a + b;
    }
}

Calculator calc = new Calculator();       // 객체를 하나 만든다
int result = calc.add(1, 2);              // 그 객체의 기능을 쓴다 → 3
```

### ② 생성자

- 객체를 `new`로 만들 때 **딱 한 번 실행되는 특별한 메서드**. 이름이 클래스 이름과 같고 반환 타입이 없다.
- 객체가 일하는 데 꼭 필요한 값을 이때 받아 둔다.

```java
public class OrderService {
    private final PaymentClient paymentClient;      // 이 객체가 일하려면 필요한 다른 객체

    public OrderService(PaymentClient paymentClient) {   // 생성자
        this.paymentClient = paymentClient;              // 받은 것을 필드에 보관
    }
}
```

- `private`: 이 클래스 안에서만 쓸 수 있다는 **접근 제어자**. 밖에서 마음대로 바꾸지 못하게 숨긴다.
- `final`: **한 번 값을 넣으면 바꿀 수 없다.** 생성자에서 넣은 뒤로는 고정된다. 3장에서 이게 왜 중요한지 나온다.
- `this.paymentClient`: "이 객체의 필드 `paymentClient`"라는 뜻. 매개변수 이름과 필드 이름이 같아서 구분하려고 쓴다.

### ③ 인터페이스와 다형성

- **인터페이스**: "이런 메서드가 있어야 한다"는 **약속(목록)만** 적은 것. 실제 동작 코드는 없다.
- **구현 클래스**: 인터페이스의 약속을 실제 코드로 채운 클래스. `implements`로 표시한다.
- **다형성**: 인터페이스 타입 변수에 어떤 구현 객체든 넣을 수 있는 것. 쓰는 쪽은 구현이 뭔지 몰라도 된다.

```java
public interface PaymentClient {          // 약속: "pay 메서드가 있어야 한다"
    String pay(long amount);
}

public class RealPaymentClient implements PaymentClient {    // 진짜 결제 서버를 부르는 구현
    public String pay(long amount) { /* HTTP로 결제 서버 호출 */ return "OK"; }
}

public class FakePaymentClient implements PaymentClient {    // 테스트용 가짜 구현
    public String pay(long amount) { return "OK"; }         // 아무것도 안 부르고 성공
}

PaymentClient client = new FakePaymentClient();   // 인터페이스 타입에 가짜 구현을 넣어도
client.pay(1000);                                 // 쓰는 코드는 똑같다
```

왜 중요한가: 쓰는 쪽(`OrderService`)이 `PaymentClient`라는 약속에만 기대면, 진짜를 가짜로 **바꿔 끼우기 쉽다.** 스프링의 DI가 바로 이 "바꿔 끼우기"를 대신 해 준다.

### ④ 어노테이션 `@`

- `@Service`, `@Test`처럼 `@`로 시작하는 것. **코드에 붙이는 표시(라벨)** 다.
- 어노테이션 자체는 아무 일도 하지 않는다. **그 표시를 읽는 프로그램**(스프링, JUnit, Lombok)이 보고 행동한다.
  - JUnit은 `@Test`가 붙은 메서드를 찾아 실행한다.
  - 스프링은 `@Service`가 붙은 클래스를 찾아 객체로 만든다 (4장).
  - Lombok은 `@Getter`를 보고 컴파일 중에 getter 코드를 만든다 ([01-gradle.md](01-gradle.md) 11장).

### ⑤ `static`과 `main`

- `static`: 객체를 만들지 않고 **클래스 이름으로 바로** 쓰는 메서드나 필드. 예: `Math.max(1, 2)`.
- `public static void main(String[] args)`: Java 프로그램의 **출발점**. `java` 명령으로 실행하면 JVM이 이 메서드를 가장 먼저 부른다.
  - 아직 아무 객체도 없을 때 불려야 하므로 `static`이다.
  - `void`: 돌려주는 값이 없다.
  - `String[] args`: 실행할 때 붙인 인자들(문자열 배열). 예: `java -jar app.jar --server.port=9090`의 `--server.port=9090`.

### ⑥ `클래스이름.class`

- `OrderServiceApplication.class`처럼 클래스 이름 뒤에 `.class`를 붙이면 **"그 클래스 자체에 대한 정보"** 를 값으로 넘길 수 있다.
- 객체가 아니라 설계도를 건네는 것이다. 스프링은 이걸 받아서 "이 클래스에 붙은 어노테이션이 뭐지? 이 클래스가 어느 패키지에 있지?"를 읽는다 (7장).

📚 [Java 튜토리얼: 클래스와 객체](https://dev.java/learn/classes-objects/), [인터페이스](https://dev.java/learn/interfaces/), [어노테이션](https://dev.java/learn/annotations/)

## 1. 스프링이 없으면: 객체를 직접 만들고 연결하기

주문 서버에는 앞으로 이런 객체들이 생긴다 (예정 코드, 이름은 예시).

```
OrderController ──필요──▶ OrderService ──필요──▶ OrderRepository
                                      └──필요──▶ ProductRepository
                                      └──필요──▶ PaymentClient
```

스프링 없이 직접 만들면 이렇게 된다.

```java
public class OrderService {
    private final OrderRepository orderRepository = new OrderRepository();
    private final ProductRepository productRepository = new ProductRepository();
    private final PaymentClient paymentClient = new RealPaymentClient();   // ← 진짜 결제를 직접 지정
}
```

생기는 문제:

| 문제 | 설명 |
|---|---|
| 바꿔 끼우기 어렵다 | 테스트할 때 `RealPaymentClient` 대신 가짜를 쓰고 싶어도 `OrderService` 코드를 고쳐야 한다. 테스트할 때마다 진짜 결제 서버가 불린다 |
| 같은 객체가 여러 개 생긴다 | `OrderService`도 `ProductService`도 각자 `new ProductRepository()`를 하면 같은 역할의 객체가 여러 개가 된다. DB 연결 같은 비싼 자원을 여러 벌 만들 수 있다 |
| 만드는 순서와 연결을 누군가 다 알아야 한다 | 객체가 수십 개가 되면 "무엇을 먼저 만들고 무엇에 넣어 줄지"를 적는 코드가 거대해진다 |

핵심 원인: **객체가 자기에게 필요한 객체를 직접 만든다.** 만드는 책임과 쓰는 책임이 한 곳에 섞여 있다.

## 2. IoC 컨테이너와 빈: 스프링이 객체를 대신 만든다

### IoC (Inversion of Control, 제어의 역전)

- 원래: 내 코드가 객체를 만들고(`new`), 연결하고, 언제 쓸지 정한다. 내 코드가 **제어권**을 갖는다.
- 스프링: 스프링이 객체를 만들고 연결한다. 내 코드는 "나는 이게 필요해"라고 **선언만** 한다. 제어권이 스프링으로 **뒤집혔다(역전)**.
- 비유: 직접 장 보고 요리하던 것(내 코드가 `new`)에서, 식당에 주문하면 차려 주는 것(스프링이 만들어 줌)으로.

### IoC 컨테이너와 빈

- **IoC 컨테이너**: 객체를 만들고 보관하고 연결해 주는 스프링의 핵심 부품. 코드에서는 `ApplicationContext`(애플리케이션 컨텍스트)라는 이름으로 나온다.
- **빈(Bean)**: 컨테이너가 만들고 관리하는 객체. "스프링이 관리하는 객체" = 빈.
- 빈은 기본적으로 **하나만** 만든다 (싱글톤). `ProductRepository` 빈은 서버 전체에 하나이고, 필요한 곳마다 **같은 객체**를 나눠 준다. 1장의 "같은 객체가 여러 개" 문제가 풀린다.

```
            ApplicationContext (IoC 컨테이너)
┌──────────────────────────────────────────────────────┐
│  [orderController]  [orderService]  [productRepository] │  ← 빈들 (각각 1개씩)
│  [dataSource]  [dispatcherServlet]  [tomcat ...]       │  ← 스프링 부트가 만든 빈들 (8장)
└──────────────────────────────────────────────────────┘
```

📚 [Spring Framework: IoC 컨테이너](https://docs.spring.io/spring-framework/reference/core/beans/introduction.html)

## 3. DI(의존성 주입): 필요한 객체를 넣어 준다

- **의존성**: 클래스가 일하려면 필요한 다른 객체. `OrderService`는 `PaymentClient`에 **의존한다**.
- **의존성 주입(Dependency Injection)**: 그 객체를 클래스가 직접 `new`로 만들지 않고, **바깥(스프링)이 넣어 주는 것**.
- IoC는 "제어권을 넘긴다"는 큰 생각이고, DI는 그걸 실현하는 구체적인 방법이다.

### 주입 방법 세 가지

```java
// ① 생성자 주입 ← 우리 프로젝트 규칙
@Service
public class OrderService {
    private final PaymentClient paymentClient;

    public OrderService(PaymentClient paymentClient) {   // 스프링이 PaymentClient 빈을 찾아서 넣어 준다
        this.paymentClient = paymentClient;
    }
}

// ② 필드 주입 ← 쓰지 않는다
@Service
public class OrderService {
    @Autowired                         // "여기에 빈을 넣어 줘"
    private PaymentClient paymentClient;   // final 을 붙일 수 없다
}

// ③ 세터 주입 ← 거의 안 쓴다
@Service
public class OrderService {
    private PaymentClient paymentClient;
    @Autowired
    public void setPaymentClient(PaymentClient paymentClient) { this.paymentClient = paymentClient; }
}
```

- 생성자가 **하나뿐이면** `@Autowired`를 붙이지 않아도 스프링이 그 생성자로 주입한다.

### 생성자 주입을 고른 이유 ([ADR-0001](../design/adr/0001-code-conventions.md) 5장)

ADR-0001 5장에 적힌 이유는 세 가지다.

| ADR의 이유 | 풀어 쓰면 | 필드 주입이면 |
|---|---|---|
| `final`이라 한 번 들어간 의존성이 바뀌지 않는다 | 0장 ②의 `final`. 서버가 도는 중에 누가 실수로 다른 객체로 바꿔치기할 수 없다 | `final`을 못 붙인다. 바뀔 수 있다 |
| 테스트에서 `new ProductService(가짜 저장소)`로 직접 만들 수 있다 | 0장 ③의 "바꿔 끼우기". 스프링 없이 순수 Java로 테스트할 수 있다 | `private` 필드라 밖에서 가짜를 넣을 방법이 없다. 스프링을 띄우거나 특별한 도구를 써야 한다 |
| 의존성이 빠졌으면 서버가 뜰 때 바로 알 수 있다 | 넣어 줄 빈이 없으면 객체를 만드는 순간(서버 시작 시) 에러가 난다 | 서버는 뜨고, 나중에 그 필드를 쓰는 순간 `NullPointerException`이 날 수 있다 |

### Lombok `@RequiredArgsConstructor`

ADR-0001의 예시 코드(예정 코드)는 생성자를 직접 쓰지 않는다.

```java
@Service
@RequiredArgsConstructor  // final 필드를 받는 생성자를 Lombok이 만들어 준다
public class ProductService {
    private final ProductRepository productRepository;
}
```

- `@RequiredArgsConstructor`: Lombok이 **컴파일 중에** `final` 필드를 모두 받는 생성자를 만들어 넣는다 ([01-gradle.md](01-gradle.md) 11장의 `annotationProcessor`).
- 컴파일된 결과는 위 ① 생성자 주입과 **똑같다.** 생성자를 손으로 쓰는 수고만 덜어 준다.

📚 [Spring Framework: 의존성 주입](https://docs.spring.io/spring-framework/reference/core/beans/dependencies/factory-collaborators.html)

## 4. 컴포넌트 스캔: 어떤 클래스를 빈으로 만들지 찾기

스프링은 어떤 클래스를 빈으로 만들어야 하는지 어떻게 알까? **표시(어노테이션)가 붙은 클래스를 찾아다닌다.** 이걸 **컴포넌트 스캔**이라고 한다.

| 어노테이션 | 뜻 | 쓰는 곳 |
|---|---|---|
| `@Component` | "이 클래스를 빈으로 만들어라"의 기본형 | 역할이 딱히 없는 부품 |
| `@Service` | `@Component` + "비즈니스 로직 담당"이라는 이름표 | Service 계층 |
| `@Repository` | `@Component` + "DB 접근 담당" 이름표 (DB 예외를 스프링 예외로 바꿔 주는 기능도 붙는다) | 저장소 계층 |
| `@Controller` / `@RestController` | `@Component` + "요청 받는 담당" 이름표 | Controller 계층 |

- 네 개 모두 결국 `@Component`다. 이름표를 다르게 붙여서 **읽는 사람이 역할을 바로 알게** 한다.
- 참고 (예정): Spring Data JPA의 `JpaRepository`를 상속한 **인터페이스**에는 `@Repository`를 붙이지 않아도 된다. 구현 클래스를 Spring Data가 만들어서 빈으로 등록한다 (JPA 주제에서 다룬다).

### 어디서부터 찾나: 시작 클래스의 패키지와 그 아래 전부

스캔은 `@SpringBootApplication`이 붙은 클래스(7장)의 **패키지부터 그 아래 모든 패키지**를 뒤진다.

```
com.minishop.orderservice                 ← OrderServiceApplication 이 여기 있다 → 여기서부터 스캔
├── member/        MemberService ...       ✅ 스캔됨
├── product/       ProductService ...      ✅ 스캔됨
└── global/        GlobalExceptionHandler  ✅ 스캔됨

com.minishop.common  SomeUtil              ❌ 스캔 안 됨 (시작 패키지 바깥)
```

- 그래서 `OrderServiceApplication.java`는 **패키지 맨 위**(`com.minishop.orderservice`)에 둔다.
- 시작 패키지 바깥에 `@Service`를 붙인 클래스를 만들면 빈이 만들어지지 않는다. 그 빈을 주입받는 곳에서 서버 시작 시 `No qualifying bean of type ...`(그 타입의 빈이 없음) 에러가 난다.

📚 [Spring Framework: 클래스패스 스캔](https://docs.spring.io/spring-framework/reference/core/beans/classpath-scanning.html), [Spring Boot: 코드 구조 잡기](https://docs.spring.io/spring-boot/reference/using/structuring-your-code.html)

## 5. `@Configuration`과 `@Bean`: 내가 못 고치는 클래스를 빈으로

라이브러리 클래스(예: 테스트용 MySQL 컨테이너)에는 `@Component`를 붙일 수 없다. 남의 코드라서 고칠 수 없기 때문이다. 이때는 **"이 객체를 빈으로 등록해 줘"라고 직접 만들어 건네는 메서드**를 쓴다.

실제 코드: `order-service/src/test/java/com/minishop/orderservice/TestcontainersConfiguration.java:9-17`

```java
@TestConfiguration(proxyBeanMethods = false)   // 테스트용 설정 클래스
class TestcontainersConfiguration {

    @Bean                                       // 이 메서드가 돌려주는 객체를 빈으로 등록
    @ServiceConnection                          // 이 컨테이너의 접속 정보로 DB 연결을 설정 (11장)
    MySQLContainer mysqlContainer() {
        return new MySQLContainer(DockerImageName.parse("mysql:latest"));   // 직접 new 해서 건넨다
    }
}
```

- `@Configuration`: "이 클래스는 빈을 만드는 설정 모음이다". `@TestConfiguration`은 그 테스트 전용 버전이다.
- `@Bean`: 메서드가 **돌려주는 객체**를 빈으로 등록한다. 빈 이름은 메서드 이름(`mysqlContainer`)이 된다.
- `proxyBeanMethods = false`: 프록시와 관련된 옵션이다. 프록시를 배울 때 다시 본다. 지금은 "설정 클래스를 가볍게 만드는 옵션" 정도로 넘어간다.
- 앞으로 5단계에서 결제 서버를 부르는 `RestClient`도 이런 `@Bean` 메서드로 만들게 될 가능성이 크다 (예정).

| 빈 등록 방법 | 언제 | 예 |
|---|---|---|
| `@Component` 계열 + 컴포넌트 스캔 | **내가 만든 클래스** | `@Service ProductService` |
| `@Configuration` + `@Bean` | **남이 만든 클래스**, 또는 만들 때 설정이 필요한 객체 | `MySQLContainer`, `RestClient` |

> 참고: `mysql:latest`는 생성 도구가 넣은 값이다. [ADR-0007](../design/adr/0007-tech-stack.md) 3장은 테스트도 MySQL 8.4를 쓰기로 했다. 버전을 맞추는 건 기능 개발 이슈에서 할 일이다.
>
> **PR #18 이후:** `mysql:8.4`로 고정했고, `.withCommand(...)`로 Docker Compose와 같은 MySQL 옵션을 준다 ([05-docker-compose.md](05-docker-compose.md) 11장).

📚 [Spring Framework: @Bean과 @Configuration](https://docs.spring.io/spring-framework/reference/core/beans/java/basic-concepts.html)

## 6. 스프링과 스프링 부트는 무엇이 다른가

| | 스프링 (Spring Framework) | 스프링 부트 (Spring Boot) |
|---|---|---|
| 정체 | IoC 컨테이너, DI, Spring MVC, 트랜잭션 등 **기능 모음** | 스프링을 **쉽게 시작하고 실행하게 해 주는 도구** |
| 설정 | 필요한 빈(DB 연결, 웹 설정 등)을 개발자가 하나하나 등록 | **자동 설정**: 의존성을 보고 필요한 빈을 알아서 등록 (8장) |
| 의존성 | 라이브러리마다 서로 맞는 버전을 직접 찾아 적음 | **스타터 + BOM**: 묶음 하나만 적으면 맞는 버전으로 (9장, [01-gradle.md](01-gradle.md) 7장) |
| 실행 | 톰캣(웹 서버)을 따로 설치하고 그 안에 프로그램을 올림 | **내장 톰캣**: `java -jar` 하나로 서버가 뜬다 |
| 설정 값 | 코드나 XML 파일에 흩어짐 | `application.yaml` 한 곳 (10장) |

- 스프링 부트는 스프링을 **대신하는 게 아니다.** 스프링 **위에** 올라가서 반복되는 준비 작업을 대신 해 준다.
- 그래서 IoC, DI, 빈, 컴포넌트 스캔(2~5장)은 **스프링**의 원리이고, 자동 설정, 스타터, 내장 서버(7~10장)는 **스프링 부트**가 더해 준 것이다.
- 우리 프로젝트가 Boot 4를 고른 이유와 비용: [ADR-0007](../design/adr/0007-tech-stack.md) 2장. 핵심은 "원리(DI, 프록시, 트랜잭션)는 Boot 3이어도 같고, 바뀐 건 스타터 이름 같은 겉모습"이다.

📚 [Spring Boot 소개](https://docs.spring.io/spring-boot/index.html)

## 7. `@SpringBootApplication`과 `main`: 서버가 뜨는 출발점

실제 코드: `order-service/src/main/java/com/minishop/orderservice/OrderServiceApplication.java` (전체)

```java
package com.minishop.orderservice;                                      // 1: 이 클래스의 패키지 (= 스캔 시작점)

import org.springframework.boot.SpringApplication;                      // 3
import org.springframework.boot.autoconfigure.SpringBootApplication;    // 4

@SpringBootApplication                                                   // 6
public class OrderServiceApplication {                                   // 7

    public static void main(String[] args) {                             // 9: Java 프로그램의 출발점 (0장 ⑤)
        SpringApplication.run(OrderServiceApplication.class, args);      // 10: 스프링을 시작한다
    }

}
```

### `@SpringBootApplication` = 어노테이션 세 개를 합친 것

```
@SpringBootApplication
 ├── @SpringBootConfiguration   이 클래스도 설정 클래스다 (5장의 @Configuration 과 같은 종류)
 ├── @EnableAutoConfiguration   자동 설정을 켠다 (8장)
 └── @ComponentScan             이 클래스의 패키지부터 컴포넌트 스캔을 한다 (4장)
```

### `SpringApplication.run(OrderServiceApplication.class, args)`

- `SpringApplication.run`: 스프링 부트의 **static 메서드**(0장 ⑤). 서버 시작 과정 전체를 실행한다 (12장).
- `OrderServiceApplication.class`: "이 클래스를 기준으로 시작해"라고 **설계도 정보**를 건넨다 (0장 ⑥). 스프링은 여기 붙은 `@SpringBootApplication`을 읽고, 이 클래스의 패키지를 스캔 시작점으로 쓴다.
- `args`: 실행 인자를 그대로 넘긴다. 그래서 `java -jar order-service.jar --server.port=9090`처럼 실행할 때 설정을 바꿀 수 있다.

payment-service의 `PaymentServiceApplication.java`도 이름과 패키지만 다르고 똑같이 생겼다.

📚 [Spring Boot: @SpringBootApplication](https://docs.spring.io/spring-boot/reference/using/using-the-springbootapplication-annotation.html)

## 8. 자동 설정: 스프링 부트가 빈을 알아서 만드는 원리

우리는 아직 클래스를 하나도 안 만들었는데, 서버를 띄우면 웹 서버(톰캣), 요청 분배기(DispatcherServlet), JSON 변환기, DB 연결 객체 같은 **빈이 수백 개** 생긴다. 이걸 만드는 게 **자동 설정(auto-configuration)** 이다.

### 원리: "조건이 맞으면 이 빈을 만든다"

스프링 부트 안에는 미리 써 둔 설정 클래스(자동 설정 클래스)가 아주 많다. 각각 **조건**이 붙어 있다.

| 조건 어노테이션 | 뜻 | 예 |
|---|---|---|
| `@ConditionalOnClass` | 클래스패스에 이 클래스가 **있으면** | 톰캣 클래스가 있으면 → 내장 톰캣 빈을 만든다 |
| `@ConditionalOnMissingBean` | 개발자가 같은 타입의 빈을 **안 만들었으면** | 내가 `ObjectMapper` 빈을 직접 만들면 → 부트는 자기 것을 안 만든다 |
| `@ConditionalOnProperty` | 설정 값이 이렇게 **되어 있으면** | `spring.flyway.enabled=false`면 → Flyway를 안 돌린다 |

- **"클래스패스에 무엇이 있느냐"** 가 가장 큰 조건이다. 그래서 [01-gradle.md](01-gradle.md)에서 배운 **의존성(스타터)** 이 곧 **어떤 기능이 켜지느냐**를 정한다.
- `@ConditionalOnMissingBean` 덕분에 **내가 만든 빈이 항상 이긴다.** 자동 설정은 "개발자가 안 만들었을 때만 기본값을 채워 주는" 방식이다.

### 우리 두 서버에 대입하면

| 서버 | 클래스패스에 있는 것 (스타터) | 자동 설정이 만드는 것 | 그래서 |
|---|---|---|---|
| payment-service | webmvc, validation | 내장 톰캣, DispatcherServlet, JSON 변환기, 검증기 | DB 설정이 필요 없다. **설정 없이 바로 뜬다** (기본 포트 8080) |
| order-service | webmvc, validation, **data-jpa, flyway, mysql 드라이버** | 위 + **DataSource(DB 연결)**, JPA, Flyway | DB 연결을 만들려면 **DB 주소가 필요하다.** `application.yaml`에 주소가 없어서 **지금은 서버가 뜨지 않는다** |

order-service를 지금 그대로 띄우면 이렇게 멈춘다 (2026-12-07 `java -jar`로 실행해 확인).

```
***************************
APPLICATION FAILED TO START
***************************

Description:

Failed to configure a DataSource: 'url' attribute is not specified and no embedded datasource could be configured.

Reason: Failed to determine a suitable driver class
```

- 뜻: "JPA 스타터가 있어서 DB 연결(DataSource)을 만들려고 했는데, 접속할 주소(url)가 없다."
- 고장이 아니라 **자동 설정이 의존성을 보고 일하려 했다는 증거**다. DB 주소는 1단계(Docker로 MySQL 띄우기)에서 `application.yaml`에 넣게 된다.

> **PR #18 이후:** DB 주소는 `application.yaml`이 아니라 **`application-local.yaml`** 에 들어갔다. 기본 프로필이 `local`이라 그냥 `bootRun`하면 이 파일을 읽어서 뜬다. 지금도 이 오류를 다시 볼 수 있다: `--spring.profiles.active=prod`로 띄우면 `local` 파일을 안 읽어서 똑같이 멈춘다 (2026-12-09 확인, [06-spring-profiles.md](06-spring-profiles.md) 5장). payment-service 포트는 8081로 바뀌었다.

### 무엇이 켜졌는지 보는 법

실행할 때 `--debug`를 붙이면 **조건 평가 보고서(CONDITIONS EVALUATION REPORT)** 가 찍힌다. 어떤 자동 설정이 조건을 만족해서 켜졌고(Positive matches), 어떤 건 왜 꺼졌는지(Negative matches) 나온다.

📚 [Spring Boot: 자동 설정](https://docs.spring.io/spring-boot/reference/using/auto-configuration.html)

## 9. 스타터: 의존성 묶음

- **스타터(starter)**: "이 기능을 쓰려면 필요한 라이브러리 묶음"을 한 줄로 받게 해 주는 의존성.
- `spring-boot-starter-webmvc` 한 줄이면 Spring MVC, 내장 톰캣, JSON 변환(Jackson 3) 등이 **같이** 따라온다. 하나씩 적을 필요가 없다.
- 스타터가 끌고 온 라이브러리가 클래스패스에 들어가면 → 8장의 `@ConditionalOnClass` 조건이 맞아서 → 자동 설정이 켜진다.

```
build.gradle 에 스타터 한 줄
      ↓ (Gradle 이 관련 .jar 를 줄줄이 받음)
클래스패스에 톰캣, Spring MVC, Jackson ...
      ↓ (@ConditionalOnClass 만족)
자동 설정이 톰캣 빈, DispatcherServlet 빈 ... 생성
      ↓
java -jar 하나로 웹 서버가 뜬다
```

실제 코드: `order-service/build.gradle:22-28`

```groovy
implementation 'org.springframework.boot:spring-boot-starter-data-jpa'     // JPA → DataSource, JPA 자동 설정
implementation 'org.springframework.boot:spring-boot-starter-flyway'       // Flyway 자동 설정
implementation 'org.springframework.boot:spring-boot-starter-validation'   // 검증기 자동 설정
implementation 'org.springframework.boot:spring-boot-starter-webmvc'       // 톰캣, MVC 자동 설정
implementation 'org.flywaydb:flyway-mysql'
compileOnly 'org.projectlombok:lombok'
runtimeOnly 'com.mysql:mysql-connector-j'
```

- Boot 4에서는 스타터와 자동 설정이 **기능별로 잘게 나뉘었다.** Boot 3의 `spring-boot-starter-web`이 Boot 4에서는 `spring-boot-starter-webmvc`다. 인터넷 예제의 스타터 이름을 그대로 쓰면 안 되는 이유다 ([ADR-0007](../design/adr/0007-tech-stack.md) 2장).
- 스타터가 실제로 무엇을 끌고 오는지는 이 명령으로 본다 ([01-gradle.md](01-gradle.md) 13장).

```bash
./gradlew dependencies --configuration runtimeClasspath
```

📚 [Spring Boot: 스타터](https://docs.spring.io/spring-boot/reference/using/build-systems.html#using.build-systems.starters)

## 10. `application.yaml`: 설정 값

실제 코드: `order-service/src/main/resources/application.yaml` (전체)

```yaml
spring:
  application:
    name: order-service
```

- **YAML**: 들여쓰기로 계층을 나타내는 설정 파일 형식. 위 세 줄은 `spring.application.name=order-service`라는 **설정 하나**와 같다.
  - 들여쓰기는 **스페이스**로 한다 (탭 금지). 들여쓰기가 틀리면 다른 설정이 된다.
- `spring.application.name`: 이 서버의 이름. 로그나 모니터링 도구가 서버를 구분할 때 쓴다. 실제로 로그 줄마다 `--- [order-service]`처럼 이 이름이 찍힌다 (13장 로그).
- 이 파일은 `src/main/resources`에 있어서 빌드할 때 `.jar` 안에 같이 들어간다.

### 자동 설정과의 관계

자동 설정이 만드는 빈의 **값**을 바꾸는 곳이 이 파일이다.

| 설정 키 (예시) | 바꾸는 것 |
|---|---|
| `server.port: 9090` | 내장 톰캣 포트 (기본 8080) |
| `spring.datasource.url: jdbc:mysql://...` | DataSource가 접속할 DB 주소 (8장에서 빠져서 order-service가 안 뜨는 그 값. PR #18에서 `application-local.yaml`에 들어갔다) |

- 같은 키를 실행 인자(`--server.port=9090`, 7장의 `args`)나 환경 변수로도 줄 수 있다. 여러 곳에 있으면 정해진 우선순위대로 하나가 이긴다.
- 비밀번호 같은 비밀 값은 이 파일에 직접 쓰지 않는다 (CLAUDE.md 규칙 6, `.env`).

📚 [Spring Boot: 외부 설정](https://docs.spring.io/spring-boot/reference/features/external-config.html)

## 11. `@SpringBootTest`: 서버가 뜨는지 확인하는 테스트

실제 코드: `order-service/src/test/java/com/minishop/orderservice/OrderServiceApplicationTests.java:7-13`

```java
@Import(TestcontainersConfiguration.class)   // 5장의 설정 클래스를 이 테스트에 포함
@SpringBootTest                              // 진짜 서버처럼 ApplicationContext 전체를 띄운다
class OrderServiceApplicationTests {

    @Test
    void contextLoads() {                    // 내용이 비어 있다
    }
}
```

- `@SpringBootTest`: 테스트를 실행할 때 `SpringApplication.run`과 비슷하게 **컨테이너 전체를 띄운다.** 컴포넌트 스캔, 자동 설정, 빈 생성과 주입이 모두 일어난다.
- `contextLoads()`는 비어 있다. **컨테이너가 에러 없이 뜨기만 하면 성공**이다. 빈이 빠졌거나(3장의 "서버가 뜰 때 바로 알 수 있다") 설정이 틀리면 실패한다.
- `@Import(TestcontainersConfiguration.class)`: 5장의 `MySQLContainer` 빈을 등록한다.
  - 테스트가 시작되면 **Docker로 MySQL 컨테이너를 띄운다** (Docker가 켜져 있어야 한다).
  - `@ServiceConnection`: 스프링 부트가 그 컨테이너의 주소, 계정을 읽어서 **DataSource 설정에 자동으로 넣는다.**
  - 그래서 `application.yaml`에 DB 주소가 없어도 **테스트에서는** order-service 컨테이너가 뜬다. 8장에서 `bootRun`이 실패하는 것과 비교해 보면 자동 설정이 "필요한 값만 채워지면 동작한다"는 걸 알 수 있다.
  - **PR #18 이후:** 테스트도 기본 프로필 `local`로 떠서 `application-local.yaml`을 읽는다. 그래도 DB 접속 정보는 `@ServiceConnection`이 테스트용 MySQL로 **덮어쓴다** ([06-spring-profiles.md](06-spring-profiles.md) 8장).

📚 [Spring Boot: 테스트](https://docs.spring.io/spring-boot/reference/testing/spring-boot-applications.html), [Testcontainers 서비스 연결](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)

## 12. 한 장으로 보는 서버 시작 과정

```
java -jar order-service.jar   (또는 ./gradlew bootRun)
  │
  ▼
JVM 이 main() 호출                                  ← 0장 ⑤
  │
  ▼
SpringApplication.run(OrderServiceApplication.class, args)   ← 7장
  │
  ├─ ① application.yaml, 실행 인자 같은 설정 값을 읽는다            ← 10장
  ├─ ② ApplicationContext(IoC 컨테이너)를 만든다                    ← 2장
  ├─ ③ 컴포넌트 스캔: com.minishop.orderservice 아래 @Component 계열 찾기   ← 4장
  ├─ ④ 자동 설정: 클래스패스와 조건을 보고 부트가 준비한 빈 목록 추가   ← 8장, 9장
  ├─ ⑤ 빈을 만들고 생성자 주입으로 서로 연결 (빠진 빈이 있으면 여기서 실패) ← 3장
  ├─ ⑥ (웹 서버라면) 내장 톰캣 시작 → 8080 포트에서 요청 대기
  └─ ⑦ "Started OrderServiceApplication in N seconds" 로그
```

지금 order-service는 ⑤에서 DataSource 빈을 만들다가 DB 주소가 없어 멈춘다 (8장). payment-service는 ⑦까지 간다.

> **PR #18 이후:** ① 앞에 "설정 값 모으기와 프로필 결정" 단계가 있고, 거기서 `application-local.yaml`을 읽으므로 order-service도 ⑦까지 간다 ([06-spring-profiles.md](06-spring-profiles.md) 10장).

실제 로그에서 보이는 순서: order-service도 `Tomcat initialized with port 8080`(톰캣 **준비**)까지는 찍히고 그 뒤에 실패한다. 톰캣은 ② 단계 즈음에 먼저 만들어 두고, 모든 빈이 만들어진 뒤에야 `Tomcat started`(요청 받기 **시작**)로 넘어간다. 그래서 빈 하나라도 실패하면 서버는 요청을 받기 전에 꺼진다.

## 13. 직접 해 보기

서버를 직접 띄워서 8장, 12장을 눈으로 확인한다. 모두 **서버 폴더 안**에서 실행한다.

### payment-service: 뜨는 서버

```bash
./gradlew bootRun
```
- `bootRun`: 스프링 부트 플러그인이 추가한 태스크. 컴파일하고 바로 서버를 실행한다 ([01-gradle.md](01-gradle.md) 7장).
- 결과 (2026-12-07 확인): 로그 끝에 아래 두 줄이 보이고, 터미널이 **멈춘 것처럼** 계속 떠 있다. 서버가 요청을 기다리는 중이라 정상이다.

  ```
  ... --- [payment-service] ... TomcatWebServer : Tomcat started on port 8080 (http) with context path '/'
  ... --- [payment-service] ... PaymentServiceApplication : Started PaymentServiceApplication in 0.442 seconds
  ```
- 끄기: 그 터미널에서 `Ctrl + C`.
- 아직 API가 하나도 없어서 `http://localhost:8080/`에 요청하면 **HTTP 404**가 온다 (확인함). 이것도 정상이다. 톰캣은 떠 있지만 처리할 주소가 없다는 뜻이다.
- **PR #18 이후:** payment-service 포트가 **8081**로 바뀌었다. 로그는 `Tomcat started on port 8081`, 주소는 `http://localhost:8081/`이 된다 (설정 값 기준. 바뀐 뒤 직접 띄워 보지는 않았다).

### order-service: 아직 안 뜨는 서버

```bash
./gradlew bootRun
```
- 결과 (2026-12-07 확인): `Tomcat initialized with port 8080`까지 찍힌 뒤 `APPLICATION FAILED TO START`와 `Failed to configure a DataSource` 메시지를 남기고 종료한다 (8장, 12장).
- **PR #18 이후:** 이제는 **뜨는 서버**다. 레포 맨 위에서 `docker compose up -d`로 MySQL을 먼저 띄우면, `bootRun`이 `local` 프로필로 DB에 접속해 8080에서 뜬다 (2026-12-09 확인: 웹 서버를 끄는 옵션을 붙여 띄웠을 때 `HikariPool-1 - Start completed.`, `Started OrderServiceApplication`까지 나왔다. 8080 톰캣까지 띄운 확인은 아니다). 예전처럼 실패하는 모습은 `--spring.profiles.active=prod`로 띄우면 볼 수 있다 ([06-spring-profiles.md](06-spring-profiles.md) 12장).

### 자동 설정 보고서 보기 (payment-service)

```bash
./gradlew bootRun --args='--debug'
```
- `--args='...'`: 작은따옴표 안의 값을 `main`의 `args`로 넘긴다 (7장).
- `--debug`: 스프링 부트의 디버그 모드. 시작할 때 `CONDITIONS EVALUATION REPORT`가 찍힌다.
- 로그가 아주 길다. `Positive matches:` 아래에서 `DispatcherServlet`이나 `Tomcat`이 들어간 이름을 찾아보면, 우리가 만든 적 없는 빈이 자동 설정으로 켜진 걸 볼 수 있다. (이 명령은 아직 직접 실행해 보지 않았다. 보고서 안의 정확한 클래스 이름은 실행해서 확인한다.)

## 14. 자주 헷갈리는 점

- **IoC와 DI는 같은 말인가?** → IoC는 "객체 만들기와 연결을 프레임워크에 맡긴다"는 큰 생각, DI는 그걸 하는 구체적 방법("필요한 객체를 넣어 준다")이다.
- **빈 = 모든 객체인가?** → 아니다. **스프링 컨테이너가 만들고 관리하는 객체**만 빈이다. 메서드 안에서 `new`로 만든 객체(예: 요청마다 만드는 DTO)는 빈이 아니다.
- **스프링 부트가 스프링을 대체하나?** → 아니다. 스프링 위에서 시작과 설정을 쉽게 해 주는 도구다. 원리(IoC, DI)는 스프링 것이다.
- **`@Service`와 `@Component`는 기능이 다른가?** → 빈으로 만든다는 점은 같다. `@Service`는 역할을 드러내는 이름표다.
- **의존성(dependency)이라는 말이 두 번 나온다.**
  - Gradle의 의존성: 내 프로젝트가 쓰는 **라이브러리 `.jar`** ([01-gradle.md](01-gradle.md)).
  - DI의 의존성: 내 객체가 일하려면 필요한 **다른 객체**.
  - 둘 다 "내가 무언가에 기대고 있다"는 뜻이라 같은 단어를 쓴다. 대상만 다르다.
- **order-service가 `bootRun`으로 안 뜨는 건 고장인가?** → 아니다. JPA 스타터가 있어서 자동 설정이 DB 연결을 만들려는데 DB 주소가 없을 뿐이다. 1단계에서 MySQL과 주소를 준비하면 뜬다. 테스트는 Testcontainers가 주소를 채워 줘서 뜬다 (11장).
  - **PR #18 이후:** 준비가 끝나서 이제 뜬다. Docker의 MySQL이 꺼져 있으면 DB 접속 단계에서 실패하니, `docker compose ps`로 `healthy`부터 확인한다.
