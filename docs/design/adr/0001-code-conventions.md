# ADR-0001: 코드 컨벤션

- 상태: 승인됨 (2026-12-05)
- 날짜: 2026-12-05
- 적용 범위: order-service, payment-service

## 한 줄 답변 (면접용)

국내 실무에서 흔한 방식을 기준으로, 기능 코드를 쓰기 전에 코드 규칙부터 정했습니다. 도메인별 패키지, record DTO, 감싸지 않는 성공 응답과 한 가지 모양의 에러 응답, Setter 없는 엔티티, given-when-then 테스트입니다. 공통 래퍼 대신 HTTP 상태 코드로 성공과 실패를 구분해 같은 정보를 두 번 쓰지 않게 했고, 그 대가로 래퍼를 쓰는 회사 스타일과는 다릅니다.

## 맥락

> 용어: ADR(Architecture Decision Record)은 중요한 기술 결정과 그 이유를 남기는 문서다. 코드 컨벤션은 팀이 함께 지키기로 정한 코드 작성 규칙이다.

- 코드는 사용자가 직접 입력하지만, 1번(기능 개발), 2번(리뷰), 4번(학습), 5번(면접) 세션이 모두 이 코드를 보고 말한다. 기준이 없으면 세션마다 다른 스타일의 코드를 주고, 리뷰 기준도 흔들린다.
- 사용자는 기존 코드를 보고 비슷하게 따라 쓰면서 배운다. 그래서 **처음 들어간 코드가 곧 기준**이 된다. 코드가 쌓이기 전에 정해야 한다.
- 포트폴리오라서 면접관이 이 코드를 읽는다. 국내 실무에서 흔한 모양이어야 읽기 쉽다.

결정 원칙은 세 가지다.
1. 국내 백엔드 실무에서 흔히 쓰는 방식을 고른다.
2. 규칙마다 "왜"를 적는다. 이유를 모르는 규칙은 지키기 어렵다.
3. 바꾸고 싶어지면 이 문서를 고치지 않고 새 ADR을 쓴다. 이 문서의 상태는 "ADR-000N으로 대체됨"으로 바꾼다.

## 결정 요약

| 항목 | 결정 |
|---|---|
| 패키지 구조 | 도메인별 (`member/`, `product/`, `order/`), 그 안에서 계층별 (`controller/`, `service/` …), 공통은 `global/` |
| DTO | Java `record`. 이름은 `{도메인}{동작}Request`, `{도메인}Response` |
| 성공 응답 | 감싸지 않고 데이터 그대로. 성공/실패는 HTTP 상태 코드로 구분 |
| 목록 응답 | 우리가 만든 `PageResponse<T>` (Spring의 `Page`를 그대로 내보내지 않음) |
| 에러 응답 | `{ "code", "message", "errors" }` 한 가지 모양. `ErrorCode` enum + `BusinessException` + `@RestControllerAdvice` |
| 테스트 | given-when-then 주석, `@DisplayName` 한글 문장, AssertJ, DB 테스트는 Testcontainers MySQL |
| 네이밍 | Java는 일반 관례, DB는 복수형 snake_case 테이블, API는 `/api/v1/{복수 명사}` |

- 도메인: 회원, 상품, 주문처럼 서비스가 다루는 업무 영역
- 계층: 요청 받기(controller), 업무 처리(service), DB 접근(repository)처럼 역할별로 나눈 층
- 엔티티: DB 테이블 한 행과 짝을 이루는 Java 객체
- enum: 정해진 값 몇 개만 가질 수 있는 Java 타입 (예: `ORDERED`, `CANCELED`)

아래에 항목마다 자세한 규칙과 이유를 적는다.

---

## 1. 패키지 구조: 도메인별

```
com.minishop.orderservice
├── OrderServiceApplication.java
├── global/                  여러 도메인이 같이 쓰는 것
│   ├── config/              설정 클래스 (예: JPA Auditing 켜기. 저장·수정 시각을 자동으로 채우는 JPA 기능)
│   ├── entity/              BaseTimeEntity (생성 시각, 수정 시각을 가진 공통 부모 클래스)
│   ├── error/               ErrorCode, BusinessException, ErrorResponse, GlobalExceptionHandler
│   └── response/            PageResponse
├── member/                  회원
│   ├── controller/          요청을 받는 곳 (MemberController)
│   ├── service/             비즈니스 로직: 업무 규칙을 처리하는 코드 (MemberService)
│   ├── repository/          DB 접근 (MemberRepository)
│   ├── domain/              엔티티와 enum (Member, MemberStatus)
│   └── dto/                 요청·응답 record (MemberCreateRequest, MemberResponse)
├── product/                 상품 (구조는 member와 같음)
└── order/                   주문 (구조는 member와 같음)
```

payment-service도 같은 모양이다 (`com.minishop.paymentservice.payment/…`, `global/…`). DB가 없을 때는 `repository/`를 만들지 않는다.

**규칙**
- 새 클래스는 "어느 도메인 것인가"를 먼저 정하고, 그 도메인 폴더 안의 계층 폴더에 넣는다.
- 두 개 이상의 도메인이 같이 쓰는 것만 `global/`에 넣는다. 애매하면 도메인 쪽에 둔다.
- 도메인끼리 참조하는 방향은 한쪽으로만 둔다. 주문은 상품과 회원을 알아도 되지만, 상품과 회원은 주문을 모른다. 서로 참조하면(순환 참조) 한쪽을 고칠 때 다른 쪽이 같이 깨진다.

**왜 도메인별인가**
- "주문 기능을 고친다"고 하면 `order/` 폴더 하나만 보면 된다.
- 계층별 구조(최상위에 `controller/`, `service/`를 두고 모든 도메인 클래스를 섞어 넣는 방식)는 처음엔 단순하지만, 도메인이 늘면 한 폴더에 수십 개 파일이 쌓이고 기능 하나를 고칠 때 폴더를 여러 번 오가야 한다.

**고려한 대안**
- 계층별 구조: 위 이유로 채택하지 않음.
- 도메인 안을 `api / application / domain / infrastructure`로 나누는 방식: 개념은 좋지만 이름이 낯설다. 스프링 입문 자료에서 쓰는 `controller / service / repository` 이름이 사용자에게 익숙해서 채택하지 않음.

---

## 2. DTO: record

DTO(Data Transfer Object, 데이터를 옮기기만 하는 객체)는 요청 본문을 받거나 응답을 내보낼 때 쓴다.

`record`(Java 16부터 생긴 문법)는 "값을 담기만 하는 클래스"를 짧게 쓰는 방법이다. `record`로 선언하면 Java가 생성자, 값 꺼내는 메서드(이름이 `getName()`이 아니라 `name()`), `equals`, `hashCode`, `toString`을 자동으로 만들어 준다. 한 번 만들면 값을 바꿀 수 없다(불변).

```java
// 요청 DTO: 검증 어노테이션은 record의 각 값 앞에 붙인다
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

// 응답 DTO: 엔티티 → 응답 변환은 static 메서드 from이 맡는다
public record ProductResponse(Long id, String name, Long price) {
    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getPrice());
    }
}
```

**규칙**
- 요청: `{도메인}{동작}Request` (예: `ProductCreateRequest`, `ProductUpdateRequest`, `OrderCreateRequest`)
- 응답: `{도메인}Response` (예: `ProductResponse`). 목록에서 일부만 보여 줄 때는 `{도메인}SummaryResponse`.
- 각 도메인의 `dto/` 패키지에 둔다.
- **엔티티를 응답으로 그대로 내보내지 않는다.** 컨트롤러는 엔티티를 모른다.
- 서비스는 요청 DTO를 받고 응답 DTO를 돌려준다. 엔티티를 서비스 밖으로 내보내지 않는다. (엔티티를 트랜잭션(여러 DB 작업을 "모두 성공 아니면 모두 취소"로 묶는 단위) 밖에서 다루면 생기는 문제는 2단계 OSIV(요청이 끝날 때까지 DB 연결을 열어 두는 스프링 설정) 이슈에서 직접 재현한다.)
- 요청 → 엔티티는 요청 DTO의 `toEntity()`, 엔티티 → 응답은 응답 DTO의 `static from(...)`.

**왜 record인가**
- DTO는 값을 받아서 넘기기만 하므로 값이 바뀔 일이 없다. record의 불변 성질이 딱 맞는다.
- Lombok(getter, 생성자 같은 반복 코드를 어노테이션으로 대신 만들어 주는 라이브러리) 없이도 짧다.
- 스프링 부트 4가 쓰는 Jackson 3(JSON ↔ 객체 변환 라이브러리)과 Validation(입력값 검증 라이브러리)이 record를 그대로 지원한다.

**왜 엔티티를 그대로 내보내지 않나**
- 엔티티 필드 이름을 바꾸면 API 응답도 같이 바뀌어 프론트(화면을 만드는 쪽)가 깨진다. DB 구조와 API 약속이 묶여 버린다.
- 비밀번호 같은 내보내면 안 되는 필드가 실수로 나갈 수 있다.
- 이 문제 자체가 1단계 로드맵 항목이다.

**고려한 대안**
- Lombok 클래스 DTO (`@Getter @NoArgsConstructor class ...`): 국내 레거시 코드(예전부터 있던 오래된 코드)에 많지만, Java 21을 쓰므로 표준 문법인 record를 쓴다.
- 서비스 전용 DTO(Command)를 따로 두기: 계층을 더 엄격히 나눌 수 있지만 지금 규모에서는 클래스만 늘어난다.

---

## 3. API 성공 응답 형식

**성공 응답은 감싸지 않고 데이터를 그대로 보낸다.** 성공인지 실패인지는 HTTP 상태 코드로 구분한다.

```json
// GET /api/v1/products/1 → 200 OK
{ "id": 1, "name": "키보드", "price": 50000 }
```

**목록(페이징)은 `PageResponse<T>` 한 가지 모양으로 보낸다.**

```json
// GET /api/v1/products?page=0&size=20 → 200 OK
{
  "content": [ { "id": 1, "name": "키보드", "price": 50000 } ],
  "page": 0,
  "size": 20,
  "totalElements": 135,
  "totalPages": 7,
  "hasNext": true
}
```

- `page`는 0부터 센다 (스프링 기본값).
- `<T>`는 제네릭이다. "content 안에 들어갈 타입은 쓸 때 정한다"는 뜻이다. `PageResponse<ProductResponse>`라고 쓰면 content 안에 `ProductResponse`가 들어간다.
- 스프링의 `Page` 객체를 그대로 내보내지 않는다. `Page`의 JSON 모양은 스프링 버전에 따라 바뀔 수 있어서 스프링 팀도 그대로 내보내지 말라고 안내한다.
- 커서 페이징(마지막으로 본 id 다음부터 가져오는 방식, 2단계)을 도입할 때는 그 이슈에서 형식을 따로 정한다.

**HTTP 상태 코드**

| 상황 | 상태 코드 |
|---|---|
| 조회, 수정 성공 | 200 OK |
| 생성 성공 | 201 Created (본문에 만든 데이터) |
| 삭제 성공 | 204 No Content (본문 없음) |
| 입력값이 잘못됨 | 400 Bad Request |
| 대상이 없음 | 404 Not Found |
| 지원하지 않는 HTTP 메서드 | 405 Method Not Allowed |
| 지원하지 않는 요청 형식 (`Content-Type`) | 415 Unsupported Media Type |
| 요청한 응답 형식(`Accept`)을 줄 수 없음 | 406 Not Acceptable |
| 현재 상태와 충돌 (재고 부족, 이미 취소된 주문, 중복 가입) | 409 Conflict |
| 서버 내부 오류 | 500 Internal Server Error |

**규칙**
- 컨트롤러는 `ResponseEntity<응답 타입>`을 반환한다. `ResponseEntity`는 "상태 코드 + 헤더(응답에 붙는 부가 정보) + 본문"을 한꺼번에 담는 스프링 클래스다. 상태 코드를 코드에서 눈으로 바로 볼 수 있다.
- JSON 필드 이름은 camelCase (`totalElements`). Jackson 기본값이다.
- 날짜·시간은 `LocalDateTime`, JSON에서는 `"2026-12-05T14:30:00"` 모양(ISO-8601 국제 표준 형식).
- 금액은 `Long`, 원 단위 정수. 원화는 소수점이 없고, `double`은 계산 오차가 생긴다.

**고려한 대안: 공통 래퍼** (모든 응답을 같은 모양의 겉봉투로 한 번 감싸는 방식)

```json
{ "success": true, "data": { ... }, "error": null }
```

국내 회사에서도 많이 쓰는 방식이다. 모든 응답 모양이 같다는 장점이 있다. 하지만
- HTTP 상태 코드와 `success`가 같은 정보를 두 번 말한다. 200인데 `success: false` 같은 모순이 생길 수 있다.
- 모든 컨트롤러에 감싸는 코드가 들어간다.
- 이 프로젝트는 HTTP 상태 코드를 제대로 쓰는 연습이 목적 중 하나다.

그래서 채택하지 않았다. 면접에서 "왜 래퍼를 안 썼나요?"라는 질문을 받으면 위 이유로 답한다.

---

## 4. 공통 에러 응답 형식

**모든 에러는 이 모양 하나로 보낸다.**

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
| `code` | 바뀌지 않는 에러 이름 | 프론트가 `if (code === "OUT_OF_STOCK")`처럼 분기(조건에 따라 다른 처리)할 때 |
| `message` | 사람이 읽는 설명. 문구는 바뀔 수 있다 | 화면에 그대로 보여 줄 때. 프론트가 이 문구로 분기하면 안 된다 |
| `errors` | 입력 검증 실패일 때 어느 필드가 왜 틀렸는지. 그 외에는 빈 배열 `[]` | 입력 폼에 빨간 글씨 표시할 때 |

- `errors`는 `null` 대신 빈 배열을 쓴다. 프론트가 null 검사를 안 해도 된다.
- HTTP 상태 코드는 본문에 다시 적지 않는다 (성공 응답과 같은 이유: 중복).

**구성 요소** (`global/error/` 패키지)

| 클래스 | 하는 일 |
|---|---|
| `ErrorCode` (enum) | 에러 이름, HTTP 상태, 기본 메시지를 한 곳에 모은 목록. 예: `PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다.")` |
| `BusinessException` | 우리 규칙을 어겼을 때 던지는 예외. `ErrorCode`를 하나 가진다. 예: `throw new BusinessException(ErrorCode.PRODUCT_NOT_FOUND);` |
| `ErrorResponse` (record) | 위 JSON 모양 그대로의 응답 DTO |
| `GlobalExceptionHandler` | `@RestControllerAdvice`가 붙은 클래스. 어느 컨트롤러에서 예외가 나든 여기서 잡아 `ErrorResponse`로 바꾼다 |

**예외별 처리**

| 예외 | code | 상태 |
|---|---|---|
| `BusinessException` | 예외가 가진 `ErrorCode` | `ErrorCode`에 적힌 상태 |
| 입력값 검증 실패. 요청 본문 DTO의 `@Valid` 검증 실패(`MethodArgumentNotValidException`)와 경로 변수·쿼리 파라미터에 붙인 검증 실패(`HandlerMethodValidationException`, 예: `@Positive @PathVariable Long productId`) **둘 다** | `INVALID_INPUT` | 400 |
| JSON 형식 오류 (`HttpMessageNotReadableException`), 타입 불일치 (숫자 자리에 문자, `MethodArgumentTypeMismatchException`), 필수 쿼리 파라미터 누락 (`MissingServletRequestParameterException`) | `INVALID_INPUT` | 400 |
| 없는 주소로 요청 (`GET /api/v1/abc`). 스프링이 `NoResourceFoundException`을 던진다 | `NOT_FOUND` | 404 |
| 지원하지 않는 HTTP 메서드 | `METHOD_NOT_ALLOWED` | 405 |
| JSON이 아닌 `Content-Type`(요청 본문의 형식을 알리는 헤더)으로 요청 (`text/plain` 등). 스프링이 `HttpMediaTypeNotSupportedException`을 던진다 | `UNSUPPORTED_MEDIA_TYPE` | 415 |
| 클라이언트가 `Accept`(받고 싶은 응답 형식을 알리는 헤더)에 JSON을 허용하지 않음 (`Accept: text/plain` 등). 스프링이 `HttpMediaTypeNotAcceptableException`을 던진다 | `NOT_ACCEPTABLE` | 406 |
| DB 중복 제약 위반 (`DataIntegrityViolationException`). 예: 같은 이메일로 거의 동시에 두 번 가입해서, 둘 다 "중복 아님" 조회를 통과한 뒤 DB 유니크 제약에 걸림 | 그 규칙의 도메인 에러 코드 (예: `MEMBER_EMAIL_DUPLICATED`) | 409 |
| 그 밖의 모든 예외 | `INTERNAL_SERVER_ERROR` | 500 |

- **"그 밖의 모든 예외"(500)는 마지막 그물이다.** 위 줄들이 먼저 잡아야 한다. 스프링이 던지는 예외(400, 404, 405, 406, 415)를 따로 잡지 않고 `Exception` 하나로 잡으면 사용자 실수까지 500으로 나간다 ("500 남발").
- 검증 실패가 예외 두 종류로 나뉘는 이유: 스프링 6.1부터 경로 변수·쿼리 파라미터에 붙인 검증은 `HandlerMethodValidationException`으로 따로 난다. `MethodArgumentNotValidException`만 잡으면 이 경우가 마지막 그물에 걸려 500으로 나간다.
- 406은 클라이언트가 JSON을 받지 않겠다고 한 경우라서, 에러 본문(JSON)도 돌려주지 못하고 본문 없이 나갈 수 있다. 실제 응답 모양은 공통 예외 처리 이슈에서 확인한다.
- `NOT_FOUND`(없는 주소)와 `PRODUCT_NOT_FOUND`(주소는 맞는데 그 ID의 상품이 없음)는 다르다. 앞은 공통 에러, 뒤는 도메인 에러다.
- DB 중복 제약 위반을 **어떻게** 409로 바꿀지(모든 제약 위반을 409로 바꿀지, 이메일 중복만 골라 바꿀지)는 구현 선택이다. 1단계 회원 이슈에서 정하고 구현 결정 기록(`decisions/member.md`)에 남긴다. 이 ADR이 정하는 것은 "중복 제약 위반은 500이 아니라 409로 나가야 한다"까지다.
  - 그 기록에서 함께 따질 것: `DataIntegrityViolationException`은 중복 말고도 NOT NULL 위반, 글자 수 초과, 외래 키(FK) 위반에서도 난다. 이것들은 보통 검증이 빠진 서버 버그다. "모든 제약 위반 → 409"로 바꾸면 이 버그들이 "이미 있는 이메일" 같은 엉뚱한 409로 나가 숨는다. (2차 리뷰 PR #11 질문)

- 500 응답의 `message`는 "서버 오류가 발생했습니다." 같은 일반 문구만 쓴다. 예외 메시지나 스택 트레이스(에러가 난 코드 위치 목록)를 응답에 넣으면 내부 구조가 밖으로 드러난다. 자세한 내용은 로그에만 남긴다.
- 도메인 에러 코드는 `{도메인}_{상황}`으로 짓는다: `PRODUCT_NOT_FOUND`, `MEMBER_EMAIL_DUPLICATED`, `ORDER_ALREADY_CANCELED`, `OUT_OF_STOCK`(재고 부족처럼 이름만으로 분명하면 도메인 생략 가능).
- 지금은 `ErrorCode` enum 하나에 모두 모은다. 30개가 넘는 등 너무 커지면 도메인별로 나눌지 새 ADR로 정한다.
- **주의:** 스프링에도 `org.springframework.web.ErrorResponse`라는 같은 이름의 인터페이스가 있다. IDE(IntelliJ 같은 개발 도구)가 자동으로 import할 때 우리 `global.error.ErrorResponse`인지 확인한다.

**왜 이렇게 하나**
- 에러마다 응답 모양이 다르면 프론트가 경우마다 따로 처리해야 한다.
- 예외 처리 코드를 컨트롤러마다 `try-catch`로 쓰지 않고 한 곳에 모을 수 있다.
- 처리하지 못한 예외가 스프링 기본 에러 응답(모양이 다름)이나 500으로 새어 나가는 것을 막는다.

**고려한 대안**
- RFC(인터넷 기술 표준 문서) 9457 ProblemDetail (`type`, `title`, `status`, `detail` 필드를 쓰는 국제 표준. 스프링이 기본 지원): 표준이라는 장점이 있지만 국내 실무에서는 아직 위와 같은 자체 형식이 더 흔하고, `code` 같은 필드를 따로 확장해야 한다. 나중에 바꾸기 쉽도록 `ErrorResponse`는 `GlobalExceptionHandler` 한 곳에서만 만든다.
- 에러마다 예외 클래스 만들기 (`ProductNotFoundException` …): 클래스가 에러 수만큼 늘어난다. `ErrorCode` 하나로 구분하면 충분하다.

---

## 5. 계층별 작성 규칙

**의존성 주입: 생성자 주입**

의존성은 클래스가 일하려면 필요한 다른 객체다(예: 서비스에게 필요한 저장소). 의존성 주입은 그 객체를 클래스가 직접 `new`로 만들지 않고 스프링이 넣어 주는 것이다.

```java
@Service
@RequiredArgsConstructor  // final 필드를 받는 생성자를 Lombok이 만들어 준다
public class ProductService {
    private final ProductRepository productRepository;
}
```

- 필드에 `@Autowired`를 붙이는 방식(필드 주입)은 쓰지 않는다.
- 이유: `final`이라 한 번 들어간 의존성이 바뀌지 않는다. 테스트에서 `new ProductService(가짜 저장소)`로 직접 만들 수 있다. 의존성이 빠졌으면 서버가 뜰 때 바로 알 수 있다.

**Controller**
- 요청 받기, `@Valid`로 검증, 서비스 호출, `ResponseEntity` 반환만 한다.
- 비즈니스 로직을 넣지 않고, Repository를 직접 부르지 않는다.

**Service**
- 비즈니스 로직과 트랜잭션을 맡는다.
- 클래스에 `@Transactional(readOnly = true)`, 데이터를 바꾸는 메서드에만 `@Transactional`을 붙인다. (동작 원리와 함정은 4단계에서 직접 재현한다.)
- `ProductService` 인터페이스 + `ProductServiceImpl` 구현을 따로 만들지 않는다. 구현이 하나뿐이면 인터페이스는 파일만 늘린다.

**Repository**
- `JpaRepository<엔티티, Long>`을 상속한 인터페이스. 구현은 Spring Data JPA가 만들어 준다.

**Entity**

```java
@Entity
@Table(name = "products")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private Long price;

    @Builder
    private Product(String name, Long price) {
        this.name = name;
        this.price = price;
    }

    public void changePrice(Long price) {  // setter 대신 이름 있는 메서드
        this.price = price;
    }
}
```

- `@Getter`, `@NoArgsConstructor(access = AccessLevel.PROTECTED)`를 붙인다. 기본 생성자는 JPA가 객체를 만들 때 필요하지만, 우리 코드에서 빈 객체를 만들지 못하게 `protected`로 막는다.
- `@Setter`, `@Data`는 쓰지 않는다. 아무 곳에서나 값을 바꿀 수 있으면 "누가 이 값을 바꿨는지" 추적이 어렵다. 값 변경은 `changePrice()`, `cancel()`처럼 이유가 드러나는 메서드로 한다.
- 객체 생성은 생성자에 `@Builder`를 붙여서 한다.
- PK는 `Long id` + `@GeneratedValue(strategy = GenerationType.IDENTITY)` (MySQL의 AUTO_INCREMENT를 쓴다는 뜻).
- 생성 시각, 수정 시각은 `BaseTimeEntity`를 상속해서 자동으로 채운다 (JPA Auditing 기능).
- enum 컬럼은 `@Enumerated(EnumType.STRING)`. 기본값(ORDINAL)은 enum의 순서 번호(0, 1, 2)를 저장해서, 나중에 enum 사이에 값을 하나 끼우면 기존 데이터의 뜻이 바뀐다.
- 연관관계의 fetch 전략(연관된 데이터를 실제로 쓸 때 읽을지(LAZY), 처음에 같이 읽을지(EAGER))은 2단계 N+1(목록 조회 한 번에 쿼리가 N번 더 나가는 문제) 이슈에서 문제를 재현한 뒤 정한다.

**Lombok 사용 범위**

| 허용 | 금지 |
|---|---|
| `@Getter`, `@RequiredArgsConstructor`, `@NoArgsConstructor(access = PROTECTED)`, `@Builder`(생성자에), `@Slf4j` | `@Data`, `@Setter`, 엔티티의 `@AllArgsConstructor`, `@ToString`(연관관계가 있으면 무한 반복 위험) |

**코드 모양**
- 들여쓰기, 줄 바꿈은 IntelliJ 기본 설정을 따른다.
- **주석과 줄 바꿈은 1번 세션이 채팅으로 보여 준 코드와 똑같지 않아도 된다.** 손으로 옮겨 적으면서 설명 주석을 빼거나 내 말로 바꾸고, 긴 줄을 다르게 나눠도 된다. 1번 세션과 리뷰(자동 리뷰, 2번 세션)는 이 차이를 지적하지 않는다.
  - 이유: 보여 준 코드의 주석은 대부분 배우라고 붙인 설명이다. 글자 하나까지 맞추느라 시간을 쓰기보다, 코드의 동작과 위의 규칙이 맞는지에 집중한다.
  - 예외: 테스트의 `// given`, `// when`, `// then` 주석은 7장의 규칙이라 지킨다.
- `import com.example.*`처럼 `*`로 한꺼번에 가져오지 않는다. 어느 클래스를 쓰는지 바로 보여야 한다.

---

## 6. 네이밍 규칙

**Java**

| 대상 | 규칙 | 예 |
|---|---|---|
| 클래스, record, enum | PascalCase (단어마다 첫 글자 대문자) | `OrderService`, `OrderStatus` |
| 메서드, 변수 | camelCase (첫 단어만 소문자) | `createOrder`, `totalPrice` |
| 상수 (`static final`), enum 값 | UPPER_SNAKE_CASE | `MAX_ORDER_QUANTITY`, `CANCELED` |
| 패키지 | 소문자 한 단어, 밑줄 없음 | `order`, `global` |

| 역할 | 클래스 이름 |
|---|---|
| 컨트롤러 / 서비스 / 리포지토리 | `ProductController` / `ProductService` / `ProductRepository` |
| 엔티티 | 접미사 없이 `Product` (`ProductEntity` X) |
| 요청 / 응답 DTO | `ProductCreateRequest` / `ProductResponse` |
| 설정 | `JpaConfig` |

| 메서드 | 규칙 | 예 |
|---|---|---|
| 서비스 메서드 | 동사 + 대상 | `createProduct`, `getProduct`, `getProducts`, `cancelOrder` |
| `get…` | 결과가 반드시 있다. 없으면 예외 | `getProduct(id)` → 없으면 `PRODUCT_NOT_FOUND` |
| `find…` | 결과가 없을 수 있다. `Optional`이나 빈 리스트 | `findByEmail(email)` (Repository) |
| boolean | `is`, `has`, `can`으로 시작 | `isCanceled()`, `hasStock()` |

`Optional`은 "값이 있을 수도, 없을 수도 있다"를 담는 상자다. `null`을 바로 돌려주면 받는 쪽이 검사를 잊어 `NullPointerException`이 나기 쉬운데, `Optional`로 감싸면 꺼낼 때 없을 경우를 처리하도록 강제된다.

**DB**

| 대상 | 규칙 | 예 |
|---|---|---|
| 테이블 | 복수형 snake_case | `members`, `products`, `orders`, `order_items` |
| 컬럼 | snake_case | `total_price`, `created_at` |
| PK | `id` | |
| FK 컬럼 | `{참조 테이블 단수형}_id` | `member_id`, `product_id` |
| 생성·수정 시각 | `created_at`, `updated_at` | |
| 인덱스 / 유니크 / FK 제약 이름 | `idx_{테이블}_{컬럼}` / `uk_{테이블}_{컬럼}` / `fk_{테이블}_{참조 테이블}` | `idx_orders_member_id`, `uk_members_email` |
| Flyway 파일 | `V{번호}__{설명}.sql` (밑줄 2개, 설명은 snake_case) | `V1__create_products.sql` |

- 테이블을 복수형으로 하는 이유: `order`는 MySQL 예약어(SQL 문법에 쓰이는 단어, `ORDER BY`)라서 테이블 이름으로 쓰면 매번 따옴표로 감싸야 한다. `orders`만 예외로 두지 않고 전부 복수형으로 통일한다.
- Java 필드는 camelCase(`totalPrice`), DB 컬럼은 snake_case(`total_price`)다. 스프링 부트 기본 설정이 자동으로 바꿔 준다. 1단계 Flyway 이슈에서 실제 컬럼과 맞는지 확인한다.
- 한 번 적용된 Flyway 파일은 고치지 않고 새 번호 파일을 추가한다. 이유는 1단계 Flyway 이슈에서 다룬다.

**API (URL)**

| 규칙 | 예 |
|---|---|
| `/api/v1/` 로 시작 | `/api/v1/products` |
| 자원은 복수 명사, 동사 쓰지 않음. 동작은 HTTP 메서드로 | `POST /api/v1/orders` (`/createOrder` X) |
| 여러 단어는 kebab-case (하이픈) | `/api/v1/order-items` |
| 경로 변수는 `{도메인}Id` | `/api/v1/products/{productId}` |
| 명사로 표현하기 어려운 상태 변경만 하위 경로 + POST | `POST /api/v1/orders/{orderId}/cancel` |
| 쿼리 파라미터는 camelCase | `?page=0&size=20&sort=createdAt,desc` |

`v1`은 API 버전이다. 나중에 응답 모양을 크게 바꿔야 할 때 `v2`를 따로 열면 기존 프론트가 깨지지 않는다.

---

## 7. 테스트 작성 규칙

**테스트 종류**

| 종류 | 무엇을 | 도구 | 예 |
|---|---|---|---|
| 단위 | 엔티티, 서비스의 로직 하나 | JUnit 5 + AssertJ + Mockito(가짜 객체), **스프링 없이** | 재고 차감 계산, 없는 상품이면 예외 |
| 슬라이스 | 웹 계층만 / JPA만 | `@WebMvcTest` + `@MockitoBean` / `@DataJpaTest` + Testcontainers MySQL | 입력 검증과 에러 응답 형식, 쿼리 |
| 통합 | 서버 전체 | `@SpringBootTest` + Testcontainers MySQL | API 하나 처음부터 끝까지, 동시성 |

- JUnit 5: Java 테스트를 만들고 실행하는 기본 도구
- AssertJ: "결과가 이 값이어야 한다"는 검증을 읽기 쉬운 문장처럼 쓰게 해 주는 라이브러리
- Testcontainers: 테스트할 때 Docker로 진짜 MySQL을 잠깐 띄웠다가 끝나면 지워 주는 라이브러리
- 슬라이스: 서버 전체가 아니라 한 조각(웹 계층만, JPA만)만 띄우는 테스트
- 동시성: 여러 요청이 같은 데이터를 동시에 바꾸는 상황

- DB가 필요한 테스트는 H2(메모리 DB) 대신 Testcontainers로 띄운 진짜 MySQL을 쓴다. 이유는 1단계 테스트 전략 이슈에서 직접 차이를 재현한다.
- 가짜 빈(스프링이 관리하는 객체를 테스트용 가짜로 바꾼 것)은 `@MockitoBean`을 쓴다. 스프링 부트 4에는 `@MockBean`이 없다.

**이름**
- 테스트 클래스: `{대상 클래스}Test` (`ProductServiceTest`, `ProductControllerTest`, `ProductRepositoryTest`). 통합 테스트는 `{대상}IntegrationTest`.
- 위치: `src/test/java` 아래, 대상 클래스와 같은 패키지 경로.
- 테스트 메서드: 영어로 `{테스트할 메서드}_{상황}_{기대 결과}` (`getProduct_notFound_throwsException`).
- `@DisplayName`: **한글 문장으로, 결과까지 쓴다.** "상품 조회 테스트" X → "없는 상품을 조회하면 PRODUCT_NOT_FOUND 예외가 발생한다" O. 테스트 결과 화면이 그대로 기능 명세처럼 읽힌다.

**본문: given-when-then**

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

- `// given`, `// when`, `// then` 주석으로 세 부분을 나눈다. `when`에는 테스트 대상 호출 한 줄만 둔다.
- 예외를 검증할 때만 `// when & then`으로 합칠 수 있다.
- 검증은 AssertJ의 `assertThat(...)`, 예외는 `assertThatThrownBy(...)`를 쓴다. JUnit의 `assertEquals`보다 읽기 쉽고 실패 메시지가 자세하다.
- 테스트 하나에는 확인하는 행동 하나만 둔다.
- 테스트끼리 데이터를 공유하지 않고, 실행 순서에 기대지 않는다. 어떤 테스트든 혼자 돌려도 통과해야 한다.
- 기능마다 성공 경우와 실패 경우를 함께 쓴다.

---

## 결과

**좋아지는 점**
- 1번 세션이 주는 코드, 2번 세션의 리뷰 기준, 사용자가 따라 쓰는 기준이 하나로 맞는다.
- 프론트(또는 API를 쓰는 누구든)가 성공 응답과 에러 응답 모양을 예측할 수 있다.
- 면접에서 "왜 이렇게 했나"에 답할 근거가 문서로 남는다.

**감수하는 점**
- 공통 래퍼를 쓰는 회사 스타일과는 다르다. 위 대안 설명으로 답한다.
- `ErrorCode` enum 하나에 모으면 도메인이 많아질 때 파일이 길어진다. 커지면 다시 결정한다.

**언제 코드에 들어가나**
이 문서는 규칙이고, 코드는 필요할 때 이슈 단위로 들어간다.
- `global/error/` (에러 응답): 1단계 "입력 검증과 공통 예외 처리" 이슈
- `BaseTimeEntity`, 엔티티 규칙: 1단계 첫 엔티티를 만드는 이슈
- `PageResponse`: 첫 목록 조회 API 이슈

## 보완 기록

(승인된 뒤 결정은 그대로 두고 보완한 내용. 쓰는 법은 [README](README.md)의 "승인된 ADR을 고칠 때".)

| 날짜 | 무엇을 | 왜 | PR |
|---|---|---|---|
| 2026-12-06 | "한 줄 답변" 추가 | ADR 템플릿에 새 칸이 생겨 맞춤 (PR #7 리뷰 N2) | #8 |
| 2026-12-06 | 4장 "예외별 처리"에 없는 주소(404 `NOT_FOUND`), 지원하지 않는 Content-Type(415 `UNSUPPORTED_MEDIA_TYPE`), DB 중복 제약 위반(409) 추가. 3장 상태 코드 표에 415 추가 | 빠진 경우. "그 밖의 모든 예외 → 500"만 있으면 이 세 경우가 500으로 나간다. 세 번째는 비즈니스 규칙(이메일 중복 409)과 다른 응답이 나가는 버그 (2차 리뷰 P1-2) | #11 |
| 2026-12-06 | 4장 400 줄에 경로 변수·쿼리 파라미터 검증 실패(`HandlerMethodValidationException`)와 400 예외 이름 추가, 406 `NOT_ACCEPTABLE` 추가. 3장 상태 코드 표에 406 추가 | `MethodArgumentNotValidException`만 잡으면 경로 변수 검증 실패가 500으로 나간다. 406도 빠진 경우 (PR #11 리뷰 P2, P3) | #11 |
| 2026-12-07 | 5장 "코드 모양"에 "주석과 줄 바꿈은 보여 준 코드와 똑같지 않아도 된다" 추가 (테스트의 given/when/then 주석은 예외) | 사용자가 코드를 손으로 옮겨 적는다. 학습용 설명 주석과 줄 나눔까지 맞추게 하지 않고, 리뷰에서도 지적하지 않게 하려는 것 (사용자 요청) | #18 |
| (예정) | 트레이드오프 자세히 | 1단계 첫 기능 PR이 머지된 뒤, 규칙을 실제로 써 본 경험으로 채운다 | |
