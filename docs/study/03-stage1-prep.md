# 1단계 예습: 요청 하나가 처리되는 구조

- 기준: `main` (PR #14 머지 시점). Spring Boot 4.2.0, Java 21
- 앞 주제: [01-gradle.md](01-gradle.md), [02-spring-boot-basics.md](02-spring-boot-basics.md) (빈, DI, 컴포넌트 스캔, 자동 설정)
- 이번 주제에서 빼는 것: JPA 원리(영속성 컨텍스트, 변경 감지, 지연 로딩), `@Transactional`의 원리(프록시). 이 문서에서는 "이런 게 있다" 정도만 말하고, 코드가 머지되면 따로 다룬다 ([progress.md](progress.md)).

## ⚠️ 이 문서는 예습이다

- 1단계 기능 코드(Controller, Service, Entity 등)는 **아직 하나도 머지되지 않았다.**
- 그래서 이 문서는 머지된 **설계 문서**를 근거로 설명한다.

  | 근거 문서 | 이 문서에서 쓰는 곳 |
  |---|---|
  | [ADR-0001 코드 컨벤션](../design/adr/0001-code-conventions.md) | 패키지 구조, DTO, 응답 형식, 에러 처리, 계층 규칙, 이름, 테스트 |
  | [ADR-0007 기술 스택](../design/adr/0007-tech-stack.md) 4장, 5장, 8장 | JPA, Flyway, Bean Validation |
  | [API 명세](../design/api-spec.md) | 1단계 API 5개, 공통 에러, 페이징 |
  | [ERD](../design/erd.md) | 테이블, PK/FK, 설계하면서 정한 것 |
  | [로드맵 1단계](../backlog/practical-problems.md) | 1단계에서 다룰 문제 목록 |

- 코드 블록에 붙은 표시:
  - **[ADR 예시]**: ADR에 적힌 예시 코드를 옮긴 것. 규칙을 보여 주는 예시이지, 머지된 코드가 아니다.
  - **[설명용]**: 이 문서에서 흐름을 보여 주려고 만든 코드. **실제 구현은 1번 세션과 이슈에서 정해지며, 이 코드와 다를 수 있다.**
- 1단계 코드가 머지되면 이 문서에 실제 파일 경로, 줄 번호, PR 번호를 덧붙인다.

## 목차

1. HTTP 기초: 요청과 응답
2. API 주소 짓는 법: REST 스타일
3. 요청 하나가 지나가는 길 (전체 지도)
4. 계층 구조: Controller, Service, Repository
5. 패키지 구조: 도메인별로 나누기
6. DTO와 `record`
7. 엔티티 맛보기
8. Repository와 `Optional`
9. 입력 검증: Bean Validation과 `@Valid`
10. 예외와 공통 에러 응답
11. 성공 응답과 페이징: `ResponseEntity`, `PageResponse<T>`
12. DB 기초와 ERD
13. Flyway: 테이블 구조를 파일로 관리하기
14. 테스트 종류
15. 한 번에 따라가 보기: 상품 등록 요청
16. 자주 헷갈리는 점

---

## 1. HTTP 기초: 요청과 응답

### 요청과 응답

브라우저나 프론트(화면을 만드는 쪽)가 서버에 **요청(request)** 을 보내면 서버가 **응답(response)** 을 돌려준다. 이 주고받는 규칙이 **HTTP**다.

```
요청 (클라이언트 → 서버)                         응답 (서버 → 클라이언트)
┌────────────────────────────────────┐          ┌─────────────────────────────────┐
│ POST /api/v1/products HTTP/1.1     │ ← 첫 줄   │ HTTP/1.1 201 Created            │ ← 상태 코드
│ Content-Type: application/json    │ ← 헤더    │ Content-Type: application/json  │ ← 헤더
│ Accept: application/json           │          │                                 │
│                                    │          │ {"id":1,"name":"기계식 키보드",  │ ← 본문
│ {"name":"기계식 키보드",            │ ← 본문    │  "price":89000, ...}            │
│  "price":89000,"stockQuantity":100}│          └─────────────────────────────────┘
└────────────────────────────────────┘
```

| 부분 | 뜻 |
|---|---|
| **메서드** (`POST`) | 요청의 종류. 무엇을 하려는지 |
| **경로** (`/api/v1/products`) | 무엇에 대해 |
| **헤더** | 요청·응답에 붙는 부가 정보. `이름: 값` 모양 |
| **본문(body)** | 실제 데이터. 우리 프로젝트는 JSON |
| **상태 코드** (`201`) | 응답에만 있다. 결과가 어땠는지를 숫자로 |

### HTTP 메서드

| 메서드 | 뜻 | 우리 API 예 |
|---|---|---|
| GET | 조회. 데이터를 바꾸지 않는다 | `GET /api/v1/products/1` |
| POST | 생성, 또는 이름 붙이기 어려운 동작 | `POST /api/v1/products`, `POST /api/v1/orders/{orderId}/cancel` |
| PATCH | 일부만 수정 | `PATCH /api/v1/products/{productId}/price` (2단계) |
| PUT | 전체를 바꿔치기 | 우리 API에는 아직 없음 |
| DELETE | 삭제 | 우리 API에는 아직 없음 |

### 상태 코드

첫 자리 숫자만 알아도 절반은 읽힌다.

| 범위 | 뜻 | 누구 책임 |
|---|---|---|
| 2xx | 성공 | |
| 4xx | **요청이 잘못됨** | 클라이언트(요청 보낸 쪽) |
| 5xx | **서버가 처리하다 실패함** | 서버 |

우리 프로젝트에서 쓰는 코드 ([ADR-0001](../design/adr/0001-code-conventions.md) 3장):

| 상황 | 상태 코드 |
|---|---|
| 조회, 수정 성공 | 200 OK |
| 생성 성공 | 201 Created (본문에 만든 데이터) |
| 삭제 성공 | 204 No Content (본문 없음) |
| 입력값이 잘못됨 | 400 Bad Request |
| 대상이 없음 | 404 Not Found |
| 지원하지 않는 HTTP 메서드 | 405 Method Not Allowed |
| 요청한 응답 형식(`Accept`)을 줄 수 없음 | 406 Not Acceptable |
| 현재 상태와 충돌 (재고 부족, 이미 취소된 주문, 중복 가입) | 409 Conflict |
| 지원하지 않는 요청 형식(`Content-Type`) | 415 Unsupported Media Type |
| 서버 내부 오류 | 500 Internal Server Error |

**4xx와 5xx를 구분하는 게 왜 중요한가**: 사용자가 가격에 `-1000`을 넣은 건 사용자 실수(400)다. 이걸 500으로 응답하면 "서버가 고장 났다"는 거짓 신호가 되고, 진짜 서버 고장과 섞여서 장애를 알아채기 어려워진다. ADR-0001은 이걸 **"500 남발"** 이라고 부르고 막기로 했다 (10장).

### 헤더 두 개: `Content-Type`과 `Accept`

| 헤더 | 누가 보내나 | 뜻 | 안 맞으면 |
|---|---|---|---|
| `Content-Type: application/json` | 요청 본문을 보내는 쪽 | "내가 보내는 본문은 JSON이다" | 서버가 JSON만 받는데 `text/plain`이 오면 → 415 |
| `Accept: application/json` | 요청하는 쪽 | "나는 JSON으로 받고 싶다" | 서버가 JSON밖에 못 주는데 `text/plain`만 받겠다면 → 406 |

### JSON

`{ "이름": 값 }` 모양으로 데이터를 적는 텍스트 형식. 우리 API의 요청·응답 본문은 모두 JSON이다 ([API 명세](../design/api-spec.md) 0장).

```json
{ "name": "기계식 키보드", "price": 89000, "stockQuantity": 100 }
```

서버 안에서는 JSON 글자를 Java 객체(DTO)로, Java 객체를 JSON 글자로 바꿔야 한다. 이 변환을 **Jackson**이라는 라이브러리가 한다. `spring-boot-starter-webmvc`에 들어 있고, Boot 4는 **Jackson 3**을 쓴다 ([ADR-0007](../design/adr/0007-tech-stack.md) 2장).

📚 [MDN: HTTP 개요](https://developer.mozilla.org/ko/docs/Web/HTTP/Overview), [MDN: HTTP 상태 코드](https://developer.mozilla.org/ko/docs/Web/HTTP/Status)

## 2. API 주소 짓는 법: REST 스타일

**REST 스타일**: 주소에는 **무엇(자원, 명사)** 만 쓰고, **무엇을 할지(동사)** 는 HTTP 메서드로 표현하는 방식.

```
❌ POST /createProduct        동사가 주소에 들어감
❌ GET  /getProduct?id=1
✅ POST /api/v1/products       "상품들"에 새 것을 추가 (생성)
✅ GET  /api/v1/products/1     "상품들" 중 1번을 조회
```

[ADR-0001](../design/adr/0001-code-conventions.md) 6장 규칙:

| 규칙 | 예 |
|---|---|
| `/api/v1/`로 시작 | `/api/v1/products` |
| 자원은 **복수 명사**, 동사 쓰지 않음 | `POST /api/v1/orders` (`/createOrder` X) |
| 여러 단어는 kebab-case(하이픈) | `/api/v1/order-items` |
| 경로 변수는 `{도메인}Id` | `/api/v1/products/{productId}` |
| 명사로 표현하기 어려운 상태 변경만 하위 경로 + POST | `POST /api/v1/orders/{orderId}/cancel` |
| 쿼리 파라미터는 camelCase | `?page=0&size=20` |

- **`v1`** 은 API 버전이다. 나중에 응답 모양을 크게 바꿔야 할 때 `v2`를 따로 열면 기존 프론트가 깨지지 않는다.
- **경로 변수** vs **쿼리 파라미터**:
  - 경로 변수(`/products/{productId}`): **어떤 자원인지** 콕 집는다. 없으면 주소가 성립하지 않는다.
  - 쿼리 파라미터(`?page=0&size=20`): 주소 뒤 `?` 다음에 붙는 `이름=값`. **어떻게 보여 줄지**(페이지, 개수, 정렬) 같은 선택 사항이다. 여러 개는 `&`로 잇는다.

### 1단계에서 만들 API 5개 ([API 명세](../design/api-spec.md) 1장)

| 메서드 | URL | 설명 | 성공 |
|---|---|---|---|
| POST | `/api/v1/members` | 회원 가입 | 201 |
| GET | `/api/v1/members/{memberId}` | 회원 조회 | 200 |
| POST | `/api/v1/products` | 상품 등록 | 201 |
| GET | `/api/v1/products/{productId}` | 상품 조회 | 200 |
| GET | `/api/v1/products?page=0&size=20` | 상품 목록 | 200 |

## 3. 요청 하나가 지나가는 길 (전체 지도)

`POST /api/v1/products` 요청 하나가 order-service 안에서 거치는 길이다. 4~11장은 이 그림의 칸 하나씩을 자세히 보는 것이다.

```
클라이언트
   │  POST /api/v1/products   {"name":"기계식 키보드","price":89000,"stockQuantity":100}
   ▼
┌─ 내장 톰캣 ──────────────────────────────────────────────────────────────┐
│  요청을 받아 스레드(일꾼) 하나에게 맡긴다                                   │
│     ▼                                                                    │
│  DispatcherServlet  "이 주소와 메서드를 처리할 컨트롤러 메서드는 누구지?"    │  ← 스프링 MVC의 입구
│     │  ① 주소 매칭: POST /api/v1/products → ProductController.createProduct │
│     │  ② JSON → ProductCreateRequest (Jackson)                    (6장)   │
│     │  ③ @Valid 검증 → 실패하면 바로 예외                           (9장)   │
│     ▼                                                                    │
│  ProductController   요청 받기, 서비스 호출, ResponseEntity 반환     (4장)   │
│     ▼                                                                    │
│  ProductService      업무 규칙, 트랜잭션                            (4장)   │
│     ▼                                                                    │
│  ProductRepository   DB 접근 (Spring Data JPA)                     (8장)   │
│     ▼                                                                    │
│  ─────────────── MySQL: INSERT INTO products ... ───────────────  (12장)  │
│     ▲                                                                    │
│  돌아오는 길: Entity → ProductResponse (6장) → ResponseEntity 201 (11장)   │
│     │  ④ ProductResponse → JSON (Jackson)                                │
│     ▼                                                                    │
│  어디서든 예외가 나면 → GlobalExceptionHandler(@RestControllerAdvice)     │
│                        → ErrorResponse JSON + 4xx/5xx              (10장)  │
└──────────────────────────────────────────────────────────────────────────┘
   │  201 Created  {"id":1,"name":"기계식 키보드","price":89000,"stockQuantity":100,"createdAt":"..."}
   ▼
클라이언트
```

- **DispatcherServlet**: 스프링 MVC의 **정문 안내원**. 모든 요청이 여기를 먼저 지난다. 주소와 메서드를 보고 알맞은 컨트롤러 메서드를 찾아 넘겨준다. `spring-boot-starter-webmvc`가 있으면 자동 설정이 이 빈을 만든다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 8장).
- 위에 나온 클래스들(`ProductController`, `ProductService`, `ProductRepository`)은 모두 **빈**이고, 서로 **생성자 주입**으로 연결된다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 2~4장).

📚 [Spring MVC: DispatcherServlet](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-servlet.html)

## 4. 계층 구조: Controller, Service, Repository

### 각 계층이 하는 일 ([ADR-0001](../design/adr/0001-code-conventions.md) 5장)

| 계층 | 하는 일 | 하지 않는 일 | 비유 (식당) |
|---|---|---|---|
| **Controller** | 요청 받기, `@Valid`로 검증, 서비스 호출, `ResponseEntity` 반환 | 비즈니스 로직, Repository 직접 호출 | 홀 직원: 주문 받고 음식 내감 |
| **Service** | 비즈니스 로직(업무 규칙), 트랜잭션 | HTTP를 몰라야 한다 (상태 코드, 헤더 X) | 주방장: 실제 요리 |
| **Repository** | DB 접근 | 업무 규칙 | 창고 관리자: 재료 꺼내고 넣기 |

**비즈니스 로직**: "재고가 주문 수량보다 적으면 주문할 수 없다", "이미 취소된 주문은 다시 취소할 수 없다" 같은 **업무 규칙**. HTTP나 DB와 상관없이 쇼핑몰이라면 지켜야 하는 규칙이다.

### 왜 나누나

| 이유 | 나누지 않으면 |
|---|---|
| **고칠 곳이 분명하다** | 주소 바꾸기는 Controller, 규칙 바꾸기는 Service, 쿼리 바꾸기는 Repository. 한 클래스에 다 있으면 무엇을 고칠 때마다 전부 읽어야 한다 |
| **테스트하기 쉽다** | Service는 HTTP를 모르므로 스프링 없이 `new ProductService(가짜 저장소)`로 테스트할 수 있다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 3장). 컨트롤러에 규칙이 섞이면 규칙 하나 테스트하려고 HTTP 요청을 만들어야 한다 |
| **재사용** | "상품 조회" 규칙은 상품 API에서도, 주문 생성에서도 쓴다. Service에 있으면 둘 다 부를 수 있다 |

### 호출 방향은 한쪽으로만

```
Controller ──▶ Service ──▶ Repository
     ✗ Controller → Repository 직접 호출 금지 (규칙이 서비스를 건너뛴다)
     ✗ Service → Controller 호출 금지 (아래층이 위층을 알면 안 된다)
```

### ADR-0001의 계층 규칙 몇 가지

- **Service는 인터페이스를 따로 만들지 않는다.** `ProductService` 인터페이스 + `ProductServiceImpl` 구현을 나누는 회사도 많지만, 구현이 하나뿐이면 파일만 늘어난다.
- **Service에 트랜잭션**: 클래스에 `@Transactional(readOnly = true)`, 데이터를 바꾸는 메서드에만 `@Transactional`.
  - **트랜잭션**: 여러 DB 작업을 "모두 성공 아니면 모두 취소"로 묶는 단위.
  - 원리(프록시)와 함정은 4단계에서 직접 재현한다. 지금은 "Service 메서드 단위로 DB 작업이 묶인다" 정도만 알면 된다.
- **Repository는 `JpaRepository<엔티티, Long>`을 상속한 인터페이스.** 구현은 Spring Data JPA가 만든다 (8장).

📚 [Spring MVC: 어노테이션 컨트롤러](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller.html)

## 5. 패키지 구조: 도메인별로 나누기

**[ADR 예시]** [ADR-0001](../design/adr/0001-code-conventions.md) 1장

```
com.minishop.orderservice
├── OrderServiceApplication.java
├── global/                  여러 도메인이 같이 쓰는 것
│   ├── config/              설정 클래스
│   ├── entity/              BaseTimeEntity (생성·수정 시각 공통 부모)
│   ├── error/               ErrorCode, BusinessException, ErrorResponse, GlobalExceptionHandler
│   └── response/            PageResponse
├── member/                  회원
│   ├── controller/          MemberController
│   ├── service/             MemberService
│   ├── repository/          MemberRepository
│   ├── domain/              엔티티와 enum (Member)
│   └── dto/                 요청·응답 record (MemberCreateRequest, MemberResponse)
├── product/                 상품 (구조는 member와 같음)
└── order/                   주문 (구조는 member와 같음)
```

- **도메인**: 회원, 상품, 주문처럼 서비스가 다루는 업무 영역.
- 큰 칸은 **도메인별**, 그 안은 **계층별**이다.
- 모두 `com.minishop.orderservice` 아래에 있으므로 **컴포넌트 스캔 범위 안**이다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 4장).

**왜 도메인별인가** (ADR-0001 1장)
- "주문 기능을 고친다"고 하면 `order/` 폴더 하나만 보면 된다.
- 계층별 구조(최상위에 `controller/`, `service/`를 두고 모든 도메인 클래스를 섞기)는 도메인이 늘면 한 폴더에 수십 개 파일이 쌓인다.

**도메인끼리 참조 방향** (ADR-0001 1장)
- 주문은 상품과 회원을 알아도 되지만, **상품과 회원은 주문을 모른다.**
- 서로 참조하면(순환 참조) 한쪽을 고칠 때 다른 쪽이 같이 깨진다. 나중에 서버를 나눌 때도 경계가 안 보인다 ([ADR-0005](../design/adr/0005-service-split.md) 5번 트레이드오프).

## 6. DTO와 `record`

### DTO

**DTO(Data Transfer Object)**: 데이터를 **옮기기만** 하는 객체. 요청 본문을 받을 때(Request), 응답을 내보낼 때(Response) 쓴다. 업무 규칙은 없다.

### `record` 문법 (Java 16+)

```java
public record ProductResponse(Long id, String name, Long price) { }
```

이 한 줄이 Java에게 아래 코드를 **자동으로** 만들게 한다.

```java
// record 가 대신 만들어 주는 것 (직접 쓰지 않는다)
public final class ProductResponse {
    private final Long id;                 // 필드: 모두 private final → 한 번 넣으면 못 바꿈(불변)
    private final String name;
    private final Long price;

    public ProductResponse(Long id, String name, Long price) { ... }   // 모든 값을 받는 생성자

    public Long id() { return id; }        // 값 꺼내는 메서드. getId()가 아니라 id()
    public String name() { return name; }
    public Long price() { return price; }

    // equals, hashCode, toString 도 자동
}
```

- 값 꺼내기: `response.id()` (`getId()` 아님). 헷갈리기 쉽다.
- **불변**: setter가 없고 필드가 `final`이라 만든 뒤 값을 바꿀 수 없다.

### 요청 DTO와 응답 DTO

**[ADR 예시]** [ADR-0001](../design/adr/0001-code-conventions.md) 2장

```java
// 요청 DTO: 검증 어노테이션은 record 의 각 값 앞에 붙인다
public record ProductCreateRequest(
        @NotBlank String name,
        @NotNull @Positive Long price
) {
    // 요청 → 엔티티 변환은 요청 DTO가 맡는다
    public Product toEntity() {
        return Product.builder()
                .name(name)
                .price(price)
                .build();
    }
}

// 응답 DTO: 엔티티 → 응답 변환은 static 메서드 from 이 맡는다
public record ProductResponse(Long id, String name, Long price) {
    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getPrice());
    }
}
```

(ADR 예시는 규칙을 보여 주려고 필드를 줄였다. 실제 상품 API는 `stockQuantity`, `createdAt`도 있다 ([API 명세](../design/api-spec.md) 3-1).)

- `toEntity()`: 요청 DTO → 엔티티. "DB에 저장할 객체를 만들어 줘".
- `static from(...)`: 엔티티 → 응답 DTO. `static`이라 객체 없이 `ProductResponse.from(product)`로 부른다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 0장 ⑤). 이렇게 **객체를 만들어 돌려주는 static 메서드**를 "정적 팩토리 메서드"라고 부른다. 이름(`from`)으로 "무엇으로부터 만든다"는 뜻이 드러난다.
- `Product.builder().name(name).price(price).build()`: **빌더 패턴**. Lombok `@Builder`가 만들어 준다 (7장). 값이 많을 때 생성자 `new Product(a, b, c, d)`는 순서를 헷갈리기 쉬운데, 빌더는 `.name(...)`처럼 이름을 붙여 넣는다.

**이름 규칙**: 요청은 `{도메인}{동작}Request`(`ProductCreateRequest`), 응답은 `{도메인}Response`(`ProductResponse`). 각 도메인의 `dto/` 패키지에 둔다.

### 왜 `record`인가 (ADR-0001 2장)

- DTO는 받아서 넘기기만 하므로 값이 바뀔 일이 없다. 불변이 딱 맞는다.
- Lombok 없이도 짧다.
- Boot 4의 Jackson 3(JSON 변환)과 Validation(검증)이 record를 그대로 지원한다.

### 왜 엔티티를 응답으로 그대로 내보내지 않나 (ADR-0001 2장, 로드맵 1단계)

```
❌ 엔티티를 그대로 응답                         ✅ DTO로 바꿔서 응답
Product(엔티티) ──JSON──▶ 클라이언트            Product ──from()──▶ ProductResponse ──JSON──▶ 클라이언트
   DB 컬럼 이름 = API 필드 이름                     DB 구조와 API 약속이 분리됨
```

| 엔티티를 그대로 내보내면 | 예 |
|---|---|
| DB 구조와 API 약속이 묶인다 | 엔티티 필드 이름을 바꾸면 API 응답도 바뀌어서 프론트가 깨진다 |
| 내보내면 안 되는 필드가 샌다 | 3단계에서 회원에 비밀번호 컬럼이 생기면, 회원 엔티티를 그대로 내보내는 순간 비밀번호 해시가 응답에 나간다 |

그래서 규칙이 이렇다: **컨트롤러는 엔티티를 모른다. 서비스는 요청 DTO를 받고 응답 DTO를 돌려준다.** 엔티티는 서비스 안에서만 쓴다.

📚 [dev.java: Records](https://dev.java/learn/records/)

## 7. 엔티티 맛보기

**엔티티**: DB 테이블 한 행과 짝을 이루는 Java 객체. `products` 테이블의 행 하나 = `Product` 객체 하나. JPA(Java 객체와 DB 테이블을 연결해 주는 표준 기술)가 둘 사이를 오가며 SQL을 만든다.

JPA가 **어떻게** 동작하는지(영속성 컨텍스트, 변경 감지)는 엔티티 코드가 머지된 뒤 "JPA 원리" 주제에서 다룬다. 여기서는 엔티티 코드를 **읽을 수 있는 정도**만 본다.

**[ADR 예시]** [ADR-0001](../design/adr/0001-code-conventions.md) 5장

```java
@Entity                                            // ① JPA가 관리하는 엔티티다
@Table(name = "products")                          // ② products 테이블과 짝
@Getter                                            // ③ Lombok: getter 자동 생성
@NoArgsConstructor(access = AccessLevel.PROTECTED) // ④ Lombok: 기본 생성자를 protected로
public class Product extends BaseTimeEntity {      // ⑤ 생성·수정 시각을 물려받는다

    @Id                                                   // ⑥ PK
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // ⑦ 번호는 DB(AUTO_INCREMENT)가 붙인다
    private Long id;

    private String name;
    private Long price;

    @Builder                                       // ⑧ 이 생성자로 빌더를 만든다
    private Product(String name, Long price) {
        this.name = name;
        this.price = price;
    }

    public void changePrice(Long price) {          // ⑨ setter 대신 이름 있는 메서드
        this.price = price;
    }
}
```

| 번호 | 규칙과 이유 (ADR-0001 5장) |
|---|---|
| ③ ⑨ | `@Setter`, `@Data`는 쓰지 않는다. 아무 데서나 값을 바꿀 수 있으면 "누가 이 값을 바꿨는지" 추적이 어렵다. 값 변경은 `changePrice()`, `cancel()`처럼 **이유가 드러나는 메서드**로 한다 |
| ④ | 기본 생성자(매개변수 없는 생성자)는 JPA가 DB에서 읽은 행으로 객체를 만들 때 필요하다. 하지만 우리 코드에서 `new Product()`로 빈 객체를 만들지 못하게 `protected`(같은 패키지와 자식 클래스만 쓸 수 있는 접근 제어자)로 막는다 |
| ⑤ | `extends`: **상속**. 부모 클래스(`BaseTimeEntity`)의 필드와 메서드를 물려받는다. 모든 테이블에 있는 `created_at`, `updated_at`을 엔티티마다 쓰지 않고 한 번만 쓴다. 값은 JPA Auditing 기능이 저장·수정할 때 자동으로 채운다 |
| ⑦ | `IDENTITY`: MySQL의 `AUTO_INCREMENT`(행을 넣을 때마다 DB가 번호를 1씩 늘려 붙임)를 쓴다는 뜻 |
| ⑧ | 객체 생성은 생성자에 `@Builder`를 붙여서 한다 (6장의 `Product.builder()...build()`) |

- **enum 컬럼**은 `@Enumerated(EnumType.STRING)`으로 이름(`"ORDERED"`)을 저장한다. 기본값(ORDINAL)은 순서 번호(0, 1, 2)를 저장해서, 나중에 enum 사이에 값을 하나 끼우면 기존 데이터의 뜻이 바뀐다. (주문 상태는 2단계)
- **Lombok 사용 범위**: 허용 `@Getter`, `@RequiredArgsConstructor`, `@NoArgsConstructor(access = PROTECTED)`, `@Builder`(생성자에), `@Slf4j` / 금지 `@Data`, `@Setter`, 엔티티의 `@AllArgsConstructor`, `@ToString`.
- `BaseTimeEntity`, 엔티티 규칙은 "1단계 첫 엔티티를 만드는 이슈"에서 코드로 들어온다 (ADR-0001 "언제 코드에 들어가나").

## 8. Repository와 `Optional`

### Repository

**[ADR 예시]** ADR-0001 5장의 규칙을 코드로 옮기면 이런 모양이다 **[설명용]**.

```java
public interface ProductRepository extends JpaRepository<Product, Long> {
}
```

- **`interface`인데 구현 클래스가 없다.** 서버가 뜰 때 Spring Data JPA가 구현 객체를 만들어 빈으로 등록한다. 그래서 `@Repository`도 안 붙인다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 4장 참고).
- `extends JpaRepository<...>`: 인터페이스가 다른 인터페이스를 물려받는다. `JpaRepository`에 이미 `save`, `findById`, `findAll`, `delete` 같은 메서드가 있어서 **SQL 없이** 쓸 수 있다 ([ADR-0007](../design/adr/0007-tech-stack.md) 4장 "얻는 것").

### 제네릭 `<Product, Long>`

- `< >` 안의 것을 **타입 매개변수**라고 한다. "이 클래스(인터페이스)가 다룰 타입을 **쓸 때 정한다**"는 뜻이다.
- `JpaRepository<Product, Long>` = "엔티티 타입은 `Product`, PK(id) 타입은 `Long`인 저장소".
- 그래서 `productRepository.findById(1L)`는 `Long`을 받고 `Product`를 돌려준다. 회원 저장소는 `JpaRepository<Member, Long>`으로 같은 인터페이스를 다른 타입으로 쓴다.
- 같은 문법이 `List<Product>`(Product를 담는 리스트), `ResponseEntity<ProductResponse>`, `PageResponse<ProductResponse>`(11장)에도 나온다.

### `Optional`: 없을 수도 있는 값

`findById(1L)`의 반환 타입은 `Product`가 아니라 **`Optional<Product>`** 다.

- **`Optional`**: "값이 **있을 수도, 없을 수도** 있다"를 담는 상자 (ADR-0001 6장).
- 왜 필요한가: 1번 상품이 없을 때 `null`을 바로 돌려주면, 받는 쪽이 `null` 검사를 잊고 `product.getName()`을 부르는 순간 `NullPointerException`이 난다. `Optional`로 감싸면 **꺼낼 때 "없으면 어떻게 할지"를 정하도록** 강제된다.

**[설명용]**

```java
Product product = productRepository.findById(productId)                      // Optional<Product>
        .orElseThrow(() -> new BusinessException(ErrorCode.PRODUCT_NOT_FOUND)); // 없으면 예외, 있으면 꺼냄
```

- `orElseThrow(...)`: 상자에 값이 있으면 꺼내 주고, 없으면 괄호 안에서 만든 예외를 던진다.
- `() -> new BusinessException(...)`: **람다**. "필요할 때 실행할 코드 조각"을 짧게 쓰는 문법이다. `()`는 받는 값이 없다는 뜻, `->` 오른쪽이 실행할 코드다. 값이 **없을 때만** 이 코드가 실행되어 예외 객체를 만든다.

### `get…` vs `find…` 이름 규칙 (ADR-0001 6장)

| 이름 | 약속 | 예 |
|---|---|---|
| `get…` | 결과가 **반드시 있다.** 없으면 예외 | `ProductService.getProduct(id)` → 없으면 `PRODUCT_NOT_FOUND` |
| `find…` | 결과가 **없을 수 있다.** `Optional`이나 빈 리스트 | `MemberRepository.findByEmail(email)` |

이름만 보고 "없으면 예외인지, 직접 처리해야 하는지"를 알 수 있게 하려는 규칙이다.

📚 [Spring Data JPA 레퍼런스](https://docs.spring.io/spring-data/jpa/reference/), [dev.java: 제네릭](https://dev.java/learn/generics/), [Optional (Java 21 API)](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Optional.html), [dev.java: 람다](https://dev.java/learn/lambdas/)

## 9. 입력 검증: Bean Validation과 `@Valid`

### 무엇을 검사하나

[API 명세](../design/api-spec.md) 3-1 상품 등록의 입력 규칙:

| 필드 | 타입 | 필수 | 규칙 |
|---|---|---|---|
| name | String | O | 공백만 있으면 안 됨, 100자 이하 |
| price | Long | O | 1 이상 |
| stockQuantity | Integer | O | 0 이상 |

### Bean Validation: 규칙을 어노테이션으로

**Bean Validation**: DTO 필드에 규칙 어노테이션을 붙이면 검사를 대신 해 주는 **Java 표준 규칙**. 구현체는 Hibernate Validator이고, `spring-boot-starter-validation`으로 들어와 있다 ([ADR-0007](../design/adr/0007-tech-stack.md) 8장, [01-gradle.md](01-gradle.md) 11장).

| 어노테이션 | 뜻 |
|---|---|
| `@NotNull` | `null`이면 안 됨 |
| `@NotBlank` | `null`, 빈 문자열 `""`, 공백만 `"   "` 모두 안 됨 (문자열용) |
| `@Size(max = 100)` | 길이 100 이하 |
| `@Positive` | 0보다 커야 함 (1 이상) |
| `@PositiveOrZero` | 0 이상 |
| `@Email` | 이메일 형식 |

### `@Valid`: "이 객체를 검사해라"

**[설명용]**

```java
@PostMapping("/api/v1/products")
public ResponseEntity<ProductResponse> createProduct(
        @Valid @RequestBody ProductCreateRequest request) {   // ← @Valid 가 있어야 검사가 돈다
    ...
}
```

- `@RequestBody`: "요청 본문 JSON을 이 타입(`ProductCreateRequest`)으로 바꿔서 넣어 줘" (Jackson이 변환).
- `@Valid`: "넣기 전에 그 객체에 붙은 규칙을 검사해 줘".
- 검사에 실패하면 **컨트롤러 메서드는 실행되지 않고** 스프링이 예외를 던진다 → 10장의 공통 예외 처리가 400 `INVALID_INPUT`으로 바꾼다.

### 검증 실패 예외는 두 종류다 (ADR-0001 4장)

| 어디에 붙인 검증인가 | 실패하면 나는 예외 |
|---|---|
| 요청 본문 DTO (`@Valid @RequestBody`) | `MethodArgumentNotValidException` |
| 경로 변수·쿼리 파라미터 (예: `@Positive @PathVariable Long productId`) | `HandlerMethodValidationException` (스프링 6.1부터) |

**둘 다** 400 `INVALID_INPUT`으로 바꿔야 한다. 앞의 것만 잡으면 경로 변수 검증 실패가 "그 밖의 예외"로 떨어져 500으로 나간다.

### 함정: `@Valid`를 빠뜨리면 조용히 통과한다 ([ADR-0007](../design/adr/0007-tech-stack.md) 8장)

- DTO에 `@Positive`를 붙여 놔도, 컨트롤러에서 `@Valid`를 빠뜨리면 **검사가 아예 안 돈다.** 에러도 안 난다. 음수 가격이 그대로 DB까지 간다.
- 그래서 ADR은 컨트롤러 슬라이스 테스트(`@WebMvcTest`)에 **잘못된 입력으로 400이 나는지** 꼭 쓰기로 했다 (14장).

### 어노테이션으로 못 하는 검사

- "이미 가입한 이메일인가?"처럼 **DB를 봐야 하는 규칙**은 어노테이션으로 못 한다. 서비스에서 따로 검사한다. 그래서 검사가 두 곳(DTO, 서비스)으로 나뉜다 (ADR-0007 8장 "잃는 것").

📚 [Spring Boot: Validation](https://docs.spring.io/spring-boot/reference/io/validation.html), [Spring Framework: Bean Validation](https://docs.spring.io/spring-framework/reference/core/validation/beanvalidation.html)

## 10. 예외와 공통 에러 응답

### 먼저, Java 예외

- **예외(exception)**: "정상 흐름으로는 더 진행할 수 없다"는 신호 객체.
- `throw new 예외()`: 예외를 **던진다.** 그 줄 아래 코드는 실행되지 않고, 메서드를 부른 쪽으로 거꾸로 올라간다.
- `try { ... } catch (예외 e) { ... }`: 올라오는 예외를 **잡아서** 처리한다. 아무도 안 잡으면 프로그램(요청 처리)이 실패한다.
- `RuntimeException`을 상속한 예외는 `throws` 선언이나 `try-catch`를 강제하지 않는다. 우리 `BusinessException`도 보통 이 종류로 만든다 (구체적인 모양은 이슈에서 정한다).

```
ProductService.getProduct()  ── throw BusinessException(PRODUCT_NOT_FOUND)
      ▲ 위로 올라감
ProductController.getProduct()   (안 잡음)
      ▲ 위로 올라감
DispatcherServlet  ──▶ "이 예외를 처리할 @ExceptionHandler 가 있나?" ──▶ GlobalExceptionHandler
```

### 에러 응답은 한 가지 모양 (ADR-0001 4장)

```json
// 400 Bad Request
{
  "code": "INVALID_INPUT",
  "message": "입력값이 올바르지 않습니다.",
  "errors": [
    { "field": "price", "value": "-1000", "reason": "0보다 커야 합니다" }
  ]
}

// 404 Not Found
{
  "code": "PRODUCT_NOT_FOUND",
  "message": "상품을 찾을 수 없습니다.",
  "errors": []
}
```

| 필드 | 뜻 | 누가 쓰나 |
|---|---|---|
| `code` | 바뀌지 않는 에러 이름 | 프론트가 `if (code === "OUT_OF_STOCK")`처럼 분기할 때 |
| `message` | 사람이 읽는 설명. 문구는 바뀔 수 있다 | 화면에 보여 줄 때. 이 문구로 분기하면 안 된다 |
| `errors` | 입력 검증 실패일 때 어느 필드가 왜 틀렸는지. 그 외에는 `[]` | 입력 폼에 빨간 글씨 표시 |

- `errors`는 `null` 대신 빈 배열 `[]`. 프론트가 null 검사를 안 해도 된다.
- HTTP 상태 코드는 본문에 다시 적지 않는다 (중복).

### 구성 요소 4개 (`global/error/` 패키지, ADR-0001 4장)

| 클래스 | 하는 일 |
|---|---|
| `ErrorCode` (enum) | 에러 이름, HTTP 상태, 기본 메시지를 한 곳에 모은 목록 |
| `BusinessException` | 우리 규칙을 어겼을 때 던지는 예외. `ErrorCode`를 하나 가진다 |
| `ErrorResponse` (record) | 위 JSON 모양 그대로의 응답 DTO |
| `GlobalExceptionHandler` | `@RestControllerAdvice`가 붙은 클래스. 어느 컨트롤러에서 예외가 나든 여기서 잡아 `ErrorResponse`로 바꾼다 |

### enum

**enum**: 정해진 값 몇 개만 가질 수 있는 Java 타입. 값마다 데이터를 붙일 수도 있다.

**[ADR 예시]** (ADR-0001 4장의 한 줄을 enum 모양으로 펼친 것. 전체 모양은 이슈에서 정한다)

```java
public enum ErrorCode {
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다."),
    // ... 다른 에러들
    ;
    // (상태와 메시지를 담는 필드, 생성자, getter 는 이슈에서)
}
```

- `ErrorCode.PRODUCT_NOT_FOUND`처럼 이름으로 쓴다. 오타가 나면 **컴파일 에러**라서, 문자열 `"PRODUCT_NOT_FOUND"`를 직접 쓰는 것보다 안전하다.
- 사용: `throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);`
- 에러마다 예외 클래스(`ProductNotFoundException` …)를 만들지 않는 이유: 클래스가 에러 수만큼 늘어난다. `ErrorCode` 하나로 구분하면 충분하다 (ADR-0001 4장 대안).

### `@RestControllerAdvice` + `@ExceptionHandler`

**[설명용]** 모양만 보여 주는 코드다.

```java
@RestControllerAdvice                        // 모든 컨트롤러의 예외를 여기서 받는다 (이것도 빈: 컴포넌트 스캔 대상)
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)            // 이 종류의 예외가 오면 이 메서드가 처리
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException e) {
        // e 가 가진 ErrorCode 로 상태 코드와 ErrorResponse 를 만들어 돌려준다
    }

    @ExceptionHandler(Exception.class)                    // 마지막 그물: 위에서 안 잡힌 모든 예외 → 500
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
        // 로그에는 자세히 남기고, 응답 message 는 "서버 오류가 발생했습니다." 같은 일반 문구만
    }
}
```

- 컨트롤러마다 `try-catch`를 쓰지 않고 **한 곳에 모은다.** 응답 모양이 하나로 통일된다.

### 예외별 처리 요약 (ADR-0001 4장, [API 명세](../design/api-spec.md) 0장)

| 예외 | code | 상태 |
|---|---|---|
| `BusinessException` | 예외가 가진 `ErrorCode` | `ErrorCode`에 적힌 상태 |
| 입력 검증 실패 (9장의 두 예외), JSON 형식 오류, 타입 불일치(`/products/abc`), 필수 쿼리 파라미터 누락 | `INVALID_INPUT` | 400 |
| 없는 주소 (`GET /api/v1/abc`) | `NOT_FOUND` | 404 |
| 지원하지 않는 HTTP 메서드 | `METHOD_NOT_ALLOWED` | 405 |
| `Accept`가 JSON을 허용하지 않음 | `NOT_ACCEPTABLE` | 406 |
| JSON이 아닌 `Content-Type` | `UNSUPPORTED_MEDIA_TYPE` | 415 |
| DB 중복 제약 위반 (거의 동시에 같은 이메일로 가입) | 그 도메인 에러 코드 (예: `MEMBER_EMAIL_DUPLICATED`) | 409 |
| 그 밖의 모든 예외 | `INTERNAL_SERVER_ERROR` | 500 |

- **"그 밖의 모든 예외"(500)는 마지막 그물이다.** 스프링이 던지는 예외(400, 404, 405, 406, 415)를 따로 잡지 않고 `Exception` 하나로 잡으면 사용자 실수까지 500으로 나간다 → **500 남발**.
- **500 응답에는 예외 메시지나 스택 트레이스(에러가 난 코드 위치 목록)를 넣지 않는다.** 내부 구조가 밖으로 드러난다. 자세한 내용은 로그에만 남긴다.
- `NOT_FOUND`(없는 **주소**)와 `PRODUCT_NOT_FOUND`(주소는 맞는데 그 **ID의 상품**이 없음)는 다르다.
- 주의: 스프링에도 `org.springframework.web.ErrorResponse`라는 **같은 이름**의 인터페이스가 있다. IntelliJ가 자동 import할 때 우리 `global.error.ErrorResponse`인지 확인한다.
- 이 코드는 1단계 **"입력 검증과 공통 예외 처리"** 이슈에서 들어온다.

📚 [Spring MVC: @ControllerAdvice](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-advice.html), [Spring MVC: 예외 처리](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-exceptionhandler.html), [dev.java: 예외](https://dev.java/learn/exceptions/)

## 11. 성공 응답과 페이징: `ResponseEntity`, `PageResponse<T>`

### 성공 응답은 감싸지 않는다 (ADR-0001 3장)

```json
// GET /api/v1/products/1 → 200 OK
{ "id": 1, "name": "키보드", "price": 50000 }
```

많은 회사가 쓰는 **공통 래퍼**(모든 응답을 같은 겉봉투로 감싸기)와 비교:

```json
{ "success": true, "data": { ... }, "error": null }
```

우리가 래퍼를 쓰지 않은 이유 (ADR-0001 3장):
- HTTP 상태 코드와 `success`가 **같은 정보를 두 번** 말한다. "200인데 `success: false`" 같은 모순이 생길 수 있다.
- 모든 컨트롤러에 감싸는 코드가 들어간다.
- 이 프로젝트는 HTTP 상태 코드를 제대로 쓰는 연습이 목적 중 하나다.

면접에서 "왜 래퍼를 안 썼나요?"라고 물으면 이 이유로 답한다.

### `ResponseEntity`: 상태 코드 + 헤더 + 본문

- 컨트롤러는 `ResponseEntity<응답 타입>`을 반환한다 (ADR-0001 3장).
- **상태 코드를 코드에서 눈으로 바로 볼 수 있다**는 게 이유다.

**[설명용]**

```java
return ResponseEntity.status(HttpStatus.CREATED).body(response);   // 201 + 본문
return ResponseEntity.ok(response);                                // 200 + 본문
```

### 목록은 `PageResponse<T>` (ADR-0001 3장)

```json
// GET /api/v1/products?page=0&size=20 → 200 OK
{
  "content": [ { "id": 2, "name": "무선 마우스", ... }, { "id": 1, "name": "기계식 키보드", ... } ],
  "page": 0,
  "size": 20,
  "totalElements": 2,
  "totalPages": 1,
  "hasNext": false
}
```

- **`<T>`**: 8장의 제네릭. "content 안에 들어갈 타입은 쓸 때 정한다". `PageResponse<ProductResponse>`라고 쓰면 content 안에 `ProductResponse`들이 들어간다. 회원 목록이 생기면 같은 클래스를 `PageResponse<MemberResponse>`로 다시 쓴다.
- **스프링의 `Page` 객체를 그대로 내보내지 않는다.** `Page`의 JSON 모양은 스프링 버전에 따라 바뀔 수 있어서 스프링 팀도 그대로 내보내지 말라고 안내한다. 6장의 "엔티티를 그대로 내보내지 않는다"와 같은 생각이다: **우리 API 모양은 우리가 정한 DTO로.**
- `PageResponse`는 "첫 목록 조회 API 이슈"에서 들어온다.

### 오프셋 페이징 ([API 명세](../design/api-spec.md) 3-3)

```
전체 상품 (최근 등록순)
[45][44][43]...[26] [25][24]...[6] [5][4][3][2][1]
└── page=0 ──────┘ └── page=1 ──┘ └── page=2 ──┘     (size=20 이면 한 페이지 20개)
```

- **오프셋 페이징**: 앞에서부터 `page × size`개를 **건너뛰고** `size`개를 가져오는 방식.
- `page`는 **0부터** 센다 (스프링 기본값).
- 1단계 규칙: 정렬은 **최근 등록순(id 내림차순)으로 고정**. `page`가 음수면 0으로, `size`가 100을 넘으면 100으로 고쳐서 처리하고 에러를 내지 않는다. 상품이 없으면 `content: []`, 에러 아님.
- 데이터가 많아지면 뒤 페이지일수록 "건너뛸 행"이 많아져 느려진다. 이 문제는 2단계 "목록 조회 성능" 이슈에서 재현한다.

## 12. DB 기초와 ERD

### 테이블, 행, 컬럼

```
products 테이블
┌────┬──────────────┬───────┬────────────────┬─────────────────────┐
│ id │ name         │ price │ stock_quantity │ created_at  ...     │  ← 컬럼 (열)
├────┼──────────────┼───────┼────────────────┼─────────────────────┤
│ 1  │ 기계식 키보드 │ 89000 │ 100            │ 2026-12-05 14:30:00 │  ← 행 (한 줄 = 상품 하나 = Product 객체 하나)
│ 2  │ 무선 마우스   │ 35000 │ 50             │ 2026-12-05 15:00:00 │
└────┴──────────────┴───────┴────────────────┴─────────────────────┘
```

### 키 세 가지 ([ERD](../design/erd.md) 1장)

| 키 | 뜻 | 예 |
|---|---|---|
| **PK** (기본 키) | 행 하나를 다른 행과 구분하는 값. 겹치지 않고 비지 않는다 | 모든 테이블의 `id` |
| **FK** (외래 키) | 다른 테이블의 행을 가리키는 값 | `orders.member_id` → `members.id` |
| **UK** (유니크 키) | 같은 값이 두 번 들어갈 수 없는 컬럼 | `members.email` (`uk_members_email`) |

### 전체 관계도

```mermaid
erDiagram
    members ||--o{ orders : "주문한다"
    orders ||--|{ order_items : "담는다"
    products ||--o{ order_items : "주문된다"
```

| 기호 | 뜻 | 여기서 |
|---|---|---|
| `\|\|--o{` | 하나 : 0개 이상 | 회원 한 명은 주문이 없을 수도, 여러 개일 수도 있다 |
| `\|\|--\|{` | 하나 : 1개 이상 | 주문 하나에는 주문 상품이 반드시 1개 이상 있다 |

- **1단계**에 만드는 테이블: `members`, `products`. `orders`, `order_items`는 2단계.
- 주문과 상품 사이에 `order_items`가 있는 이유: 주문 하나에 상품이 여러 개, 상품 하나도 여러 주문에 들어간다(다 대 다). 이걸 두 개의 "하나 대 여럿"으로 풀어 주는 중간 테이블이다.

### 이름과 타입 규칙 (ERD 2장, ADR-0001 6장)

| 규칙 | 이유 |
|---|---|
| 테이블은 **복수형** snake_case (`products`, `order_items`) | `order`는 MySQL 예약어(`ORDER BY`)라 테이블 이름으로 쓰면 매번 따옴표로 감싸야 한다. 하나만 예외로 두지 않고 전부 복수형으로 통일 |
| Java 필드 camelCase(`stockQuantity`) ↔ DB 컬럼 snake_case(`stock_quantity`) | 스프링 부트 기본 설정이 자동으로 바꿔 준다. 1단계 Flyway 이슈에서 실제로 맞는지 확인 |
| PK는 `BIGINT AUTO_INCREMENT` | 7장 엔티티의 `IDENTITY`와 짝 |
| 시각 컬럼은 `DATETIME(6)` | 6은 초 아래 6자리까지 저장. Java `LocalDateTime`의 자릿수와 맞추지 않으면 "저장한 값과 다시 읽은 값이 다른" 일이 생긴다 |
| 문자셋 `utf8mb4` | 한글과 이모지까지 저장 |
| 금액은 `BIGINT`(Java `Long`), 원 단위 정수 | 원화는 소수점이 없고, `double`은 계산 오차가 생긴다 (ADR-0001 3장) |

### 설계하면서 정한 것 (ERD 3장)

| 결정 | 이유 |
|---|---|
| 재고를 `products.stock_quantity` 컬럼으로 | 상품과 재고가 1:1이라 같은 테이블이 가장 단순. 4단계 "재고 동시 차감"에서 다시 검토 |
| `order_items.order_price`에 **주문 순간의 가격**을 복사 (스냅샷) | `products.price`만 보면, 상품 가격이 바뀌는 순간 지난 주문 금액까지 바뀌어 보인다 |
| `orders.total_price`를 저장 | 매번 주문 상품을 다 더하면 주문 목록이 무거워진다. 대신 값이 두 곳에 있어서 주문 만드는 코드가 둘을 맞춰야 한다 |
| FK 제약을 건다 | 없는 회원 ID로 주문을 저장하려 하면 DB가 막는다. 실무에서는 운영 편의로 FK를 안 거는 회사도 많다. 면접 질문 거리 |

## 13. Flyway: 테이블 구조를 파일로 관리하기

### 문제: 테이블은 누가 만드나

DB에 `products` 테이블이 있어야 엔티티를 저장할 수 있다. 테이블 구조(어떤 테이블에 어떤 컬럼이 있는지)를 **스키마**라고 한다. 스키마를 만드는 방법은 두 가지다.

| 방법 | 어떻게 | 문제 |
|---|---|---|
| JPA `ddl-auto` | JPA가 엔티티를 보고 테이블을 자동으로 만들거나 바꾼다 | 편하지만 **운영 DB 구조를 코드가 몰래 바꿀 수 있다** |
| **Flyway** ← 우리 선택 | 테이블을 바꾸는 SQL을 **버전 번호가 붙은 파일**로 써 두면, 서버가 뜰 때 아직 안 돌린 파일만 순서대로 실행한다 | SQL을 직접 써야 한다 |

### Flyway 파일

```
src/main/resources/db/migration/       (Flyway 기본 위치)
├── V1__create_members.sql             ← 이름 예시. 실제 파일 이름은 이슈에서 정한다
├── V2__create_products.sql
└── V3__...
```

- 이름 규칙: `V{번호}__{설명}.sql` (**밑줄 2개**, 설명은 snake_case) (ADR-0001 6장).
- Flyway는 DB 안에 "어디까지 실행했는지" 기록하는 표를 따로 두고, 새 번호 파일만 실행한다.
- `spring-boot-starter-flyway`가 있으므로 **자동 설정**이 서버 시작 때 Flyway를 돌린다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 8장). 지금 order-service가 DB 없이 안 뜨는 이유 중 하나이기도 하다.

### 규칙과 이유 ([ADR-0007](../design/adr/0007-tech-stack.md) 5장)

| 규칙 | 이유 |
|---|---|
| **한 번 적용된 파일은 고치지 않는다.** 바꾸거나 되돌릴 때도 새 번호 파일을 추가한다 | 고치면 Flyway가 파일 내용 검사(checksum)에서 실패시켜 서버가 뜨지 않는다. 무료 버전에는 되돌리기(undo) 기능도 없다 |
| JPA 설정은 `ddl-auto: validate` | 엔티티와 실제 테이블이 다르면 서버 시작 때 실패한다. 엔티티에 필드를 추가하고 SQL 파일을 빠뜨린 실수를 바로 알아챈다 |

- 얻는 것: 언제 무엇이 바뀌었는지 Git으로 추적된다. 로컬, 테스트, 운영 DB가 같은 파일로 같은 구조가 된다.
- 1단계 **"DB 스키마 버전 관리 (Flyway), ddl-auto를 운영에서 쓰지 않는 이유"** 이슈에서 위 두 실패를 직접 겪어 본다.

📚 [Spring Boot: Flyway로 DB 초기화](https://docs.spring.io/spring-boot/how-to/data-initialization.html#howto.data-initialization.migration-tool.flyway)

## 14. 테스트 종류

1단계에는 "테스트 전략" 이슈가 있다. 미리 종류만 알아 둔다 ([ADR-0001](../design/adr/0001-code-conventions.md) 7장).

| 종류 | 무엇을 | 스프링을 띄우나 | 도구 | 예 |
|---|---|---|---|---|
| **단위** | 엔티티, 서비스의 로직 하나 | ❌ 안 띄움 | JUnit 5 + AssertJ + Mockito(가짜 객체) | 재고 차감 계산, 없는 상품이면 예외 |
| **슬라이스** | 웹 계층만 / JPA만 | 일부만 | `@WebMvcTest` + `@MockitoBean` / `@DataJpaTest` + Testcontainers | 입력 검증과 에러 응답 형식, 쿼리 |
| **통합** | 서버 전체 | ✅ 전부 | `@SpringBootTest` + Testcontainers | API 하나를 처음부터 끝까지 |

- 단위 테스트가 스프링 없이 가능한 건 **생성자 주입** 덕분이다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 3장): `new ProductService(가짜 저장소)`.
- **`@MockitoBean`**: 빈 하나를 테스트용 가짜로 바꿔 끼운다. 예: 컨트롤러 테스트에서 진짜 `ProductService` 대신 가짜. **Boot 4에는 `@MockBean`이 없다** (Boot 3 예제 주의).
- DB 테스트는 H2(메모리 DB) 대신 **Testcontainers로 띄운 진짜 MySQL**을 쓴다. H2와 MySQL의 동작 차이(예: 이메일 대소문자 비교)를 1단계 테스트 전략 이슈에서 재현한다.
- 이미 있는 통합 테스트 하나: `OrderServiceApplicationTests` ([02-spring-boot-basics.md](02-spring-boot-basics.md) 11장).

### 쓰는 모양: given-when-then

**[ADR 예시]** ADR-0001 7장

```java
@Test
@DisplayName("재고보다 많이 주문하면 OUT_OF_STOCK 예외가 발생한다")
void decreaseStock_overQuantity_throwsException() {
    // given: 준비 (테스트에 필요한 데이터와 상황)
    Product product = Product.builder().name("키보드").price(50000L).stock(1).build();

    // when & then: 실행과 검증 (예외 검증은 둘을 합쳐도 된다)
    assertThatThrownBy(() -> product.decreaseStock(2))
            .isInstanceOf(BusinessException.class);
}
```

- `// given`, `// when`, `// then`으로 세 부분을 나눈다.
- `@DisplayName`은 **한글 문장으로 결과까지**: "상품 조회 테스트" X → "없는 상품을 조회하면 PRODUCT_NOT_FOUND 예외가 발생한다" O.
- 메서드 이름은 영어로 `{테스트할 메서드}_{상황}_{기대 결과}`.
- `assertThatThrownBy(() -> ...)`: AssertJ. 괄호 안의 람다(8장)를 실행했을 때 예외가 나는지 검사한다.
- 기능마다 **성공 경우와 실패 경우**를 함께 쓴다.

## 15. 한 번에 따라가 보기: 상품 등록 요청

3장의 지도를 코드로 따라간다. **[설명용]** 코드다. 흐름을 보여 주려고 ADR 규칙에 맞춰 만든 것이고, **실제 구현은 이슈와 1번 세션에서 정해진다.** 필드도 줄였다.

```
POST /api/v1/products
Content-Type: application/json

{ "name": "기계식 키보드", "price": 89000 }
```

**① DispatcherServlet → Controller** (`product/controller/ProductController.java`)

```java
@RestController                                   // 이 클래스는 요청을 받는 빈. 반환값을 JSON으로 바꿔 본문에 쓴다
@RequiredArgsConstructor                          // final 필드 생성자 → 생성자 주입
public class ProductController {

    private final ProductService productService;  // 스프링이 ProductService 빈을 넣어 준다

    @PostMapping("/api/v1/products")              // POST /api/v1/products 를 이 메서드가 맡는다
    public ResponseEntity<ProductResponse> createProduct(
            @Valid @RequestBody ProductCreateRequest request) {     // JSON → record, 그리고 검증

        ProductResponse response = productService.createProduct(request);   // 서비스 호출만
        return ResponseEntity.status(HttpStatus.CREATED).body(response);    // 201 + 본문
    }
}
```

- `@RestController` = `@Controller`(요청 받는 빈) + `@ResponseBody`(반환값을 JSON 본문으로).
- `@PostMapping("...")`: 주소와 메서드를 이 자바 메서드에 연결. 조회는 `@GetMapping`.
- 검증에 실패하면 이 메서드 본문은 **실행되지 않는다** (9장).

**② Controller → Service** (`product/service/ProductService.java`)

```java
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)                    // 기본은 읽기 전용 트랜잭션 (ADR-0001 5장)
public class ProductService {

    private final ProductRepository productRepository;

    @Transactional                                 // 데이터를 바꾸는 메서드에만
    public ProductResponse createProduct(ProductCreateRequest request) {
        Product product = request.toEntity();                  // 요청 DTO → 엔티티 (6장)
        Product saved = productRepository.save(product);       // 저장 → INSERT
        return ProductResponse.from(saved);                    // 엔티티 → 응답 DTO (6장)
    }
}
```

- 서비스는 **요청 DTO를 받고 응답 DTO를 돌려준다.** 엔티티(`Product`)는 이 메서드 안에서만 쓰고 밖으로 내보내지 않는다.
- HTTP를 모른다: 상태 코드 201은 컨트롤러가 정한다.

**③ Service → Repository → DB**

```java
public interface ProductRepository extends JpaRepository<Product, Long> { }
```

```sql
-- save() 를 부르면 JPA 가 대략 이런 SQL 을 만든다 (정확한 SQL 은 구현 후 SQL 로그로 확인)
INSERT INTO products (name, price, stock_quantity, created_at, updated_at) VALUES (?, ?, ?, ?, ?);
```

- `id`는 넣지 않는다. DB의 `AUTO_INCREMENT`가 붙이고(7장 ⑦), 저장 후 `saved.getId()`로 읽을 수 있다.

**④ 돌아가는 길**

```
ProductResponse(id=1, name="기계식 키보드", price=89000)
   ↓ ResponseEntity 201
   ↓ Jackson: record → JSON
201 Created
{ "id": 1, "name": "기계식 키보드", "price": 89000 }
```

**⑤ 실패하는 길 두 가지**

| 요청 | 어디서 막히나 | 응답 |
|---|---|---|
| `{"name": "", "price": -1}` | ① `@Valid` 검증 → `MethodArgumentNotValidException` → `GlobalExceptionHandler` | 400 `INVALID_INPUT`, `errors`에 `name`, `price` |
| `GET /api/v1/products/999` (없는 상품) | ② 서비스의 `findById(999).orElseThrow(...)` → `BusinessException(PRODUCT_NOT_FOUND)` → `GlobalExceptionHandler` | 404 `PRODUCT_NOT_FOUND` |

## 16. 자주 헷갈리는 점

- **DTO와 엔티티는 무엇이 다른가?** → 엔티티는 DB 테이블 행과 짝(JPA가 관리, 업무 메서드를 가짐), DTO는 API 요청·응답 모양(옮기기만). 엔티티는 서비스 밖으로 나가지 않는다.
- **record의 값은 `getName()`이 아니라 `name()`으로 꺼낸다.** 엔티티는 Lombok `@Getter`라서 `getName()`이다. 둘이 섞여 나오니 주의.
- **Repository는 인터페이스인데 어떻게 동작하나?** → Spring Data JPA가 서버 시작 때 구현 객체를 만들어 빈으로 등록한다.
- **`@Valid`를 붙였는데 검증이 안 된다?** → `@Valid`가 파라미터 앞에 있는지, DTO 필드에 규칙 어노테이션이 있는지 본다. 하나라도 빠지면 조용히 통과한다.
- **404가 두 종류다.** `NOT_FOUND`(없는 주소)와 `{도메인}_NOT_FOUND`(주소는 맞는데 데이터가 없음).
- **400과 409는 어떻게 다른가?** → 400은 요청 자체가 규칙에 안 맞음(형식, 범위). 409는 요청은 멀쩡한데 **현재 상태와 충돌**(이미 있는 이메일, 재고 부족, 이미 취소됨).
- **`Page`도 DTO처럼 보이는데 왜 안 내보내나?** → 모양을 스프링이 정하고 버전에 따라 바뀔 수 있다. 우리 API 모양은 우리가 정한 `PageResponse`로 고정한다.
- **Flyway 파일에 오타가 있어서 고치고 싶다** → 이미 적용된 파일이면 고치지 말고 새 번호 파일을 추가한다.
- **이 문서의 [설명용] 코드를 그대로 쳐도 되나?** → 아니다. 실제 코드는 이슈마다 1번 세션이 주는 코드를 따른다. 이 문서는 "그 코드가 왜 그렇게 생겼는지" 읽을 수 있게 하는 예습이다.
