# API 명세

- 작성일: 2026-12-05
- 범위: **1단계** (회원, 상품). 2단계부터의 API는 목록만 적고, 해당 단계에서 자세히 쓴다.
- 관련 문서: [요구사항](requirements.md), [ERD](erd.md), [코드 컨벤션 ADR-0001](adr/0001-code-conventions.md)

> **이 문서와 Swagger의 역할**
>
> | | 이 문서 (설계) | Swagger (구현 결과) |
> |---|---|---|
> | 언제 | 코드를 쓰기 **전**에 0번 세션이 쓴다 | 코드를 쓴 **뒤** springdoc-openapi가 자동으로 만든다 |
> | 담는 것 | 단계별 API 목록, 입력 규칙, 에러 코드, 앞으로 바뀔 점 | 실제 요청·응답 필드와 타입, 화면에서 직접 호출 |
> | 누가 보나 | 1번(구현 기준), 2번(리뷰 기준) | 사용자, 면접관, 프론트 |
> | 위치 | 이 파일 | 서버 실행 후 `http://localhost:8080/swagger-ui/index.html` |
>
> 구현이 이 문서와 다르면 둘 중 하나를 고친다. 설계를 바꾸는 것이면 이 문서를 먼저 고친다. Swagger 도입은 1단계 이슈에서 한다.
>
> - Swagger: API 문서를 웹 화면으로 보여 주고, 그 화면에서 API를 직접 호출해 볼 수 있게 해 주는 도구
> - springdoc-openapi: 컨트롤러와 DTO 코드를 읽어서 Swagger 문서를 자동으로 만들어 주는 라이브러리
> - 프론트: 화면을 만드는 쪽(프론트엔드)과 그 개발자

## 0. 공통

| 항목 | 내용 |
|---|---|
| 서버 주소 (로컬) | order-service `http://localhost:8080` |
| 요청·응답 형식 | JSON (`Content-Type: application/json`) |
| 성공 응답 | 데이터를 감싸지 않고 그대로 (ADR-0001 3장) |
| 에러 응답 | `{ "code", "message", "errors" }` (ADR-0001 4장) |
| 시각 | `"2026-12-05T14:30:00"` (ISO-8601) |
| 금액 | 원 단위 정수 |
| 인증 | 1~2단계는 없음. 3단계에서 도입 ([ADR-0002](adr/0002-authentication-in-stage3.md)) |

- JSON: `{ "이름": 값 }` 모양으로 데이터를 적는 텍스트 형식. API 요청·응답에 가장 많이 쓴다
- `Content-Type`: "본문이 어떤 형식인지" 알려 주는 HTTP 헤더(요청·응답에 붙는 부가 정보)
- ISO-8601: 날짜·시간을 적는 국제 표준 형식
- HTTP 메서드: 요청의 종류. 조회는 GET, 생성은 POST처럼 쓴다

**공통 에러** (모든 API에서 날 수 있음)

| 상황 | 상태 | code |
|---|---|---|
| 입력값 검증 실패 (요청 본문, 경로 변수, 쿼리 파라미터 모두), JSON 형식 오류, 타입 불일치 (숫자 자리에 문자), 필수 쿼리 파라미터 누락 | 400 | `INVALID_INPUT` |
| 없는 주소 (`GET /api/v1/abc`) | 404 | `NOT_FOUND` |
| 지원하지 않는 HTTP 메서드 | 405 | `METHOD_NOT_ALLOWED` |
| `Accept` 헤더가 JSON을 허용하지 않음 (`Accept: text/plain` 등). 본문 없이 나갈 수 있다 | 406 | `NOT_ACCEPTABLE` |
| JSON이 아닌 `Content-Type`으로 요청 (`text/plain` 등) | 415 | `UNSUPPORTED_MEDIA_TYPE` |
| 예상하지 못한 서버 오류 | 500 | `INTERNAL_SERVER_ERROR` |

- 이 표는 [ADR-0001](adr/0001-code-conventions.md) 4장 "예외별 처리"의 **공통 에러 줄**(`BusinessException` 줄과 DB 중복 409 줄을 뺀 나머지)과 같다. 한쪽을 고치면 다른 쪽도 고친다.
- DB 중복 제약 위반(예: 같은 이메일로 거의 동시에 가입)은 공통 에러가 아니라 각 API의 도메인 에러(예: 409 `MEMBER_EMAIL_DUPLICATED`)로 나간다. 아래 API별 에러 표를 본다.

입력값 검증 실패 응답 예:

```json
// 400 Bad Request
{
  "code": "INVALID_INPUT",
  "message": "입력값이 올바르지 않습니다.",
  "errors": [
    { "field": "email", "value": "abc", "reason": "올바른 형식의 이메일 주소여야 합니다" }
  ]
}
```

`reason` 문구는 Bean Validation(입력값 검증 라이브러리)이 만들어 주는 기본 메시지를 쓴다. 정확한 문구는 구현할 때 실제 응답으로 확인한다.

## 1. API 목록

| 단계 | 메서드 | URL | 설명 | 요구사항 |
|---|---|---|---|---|
| 1 | POST | `/api/v1/members` | 회원 가입 | M-1 |
| 1 | GET | `/api/v1/members/{memberId}` | 회원 조회 | M-2 |
| 1 | POST | `/api/v1/products` | 상품 등록 | P-1 |
| 1 | GET | `/api/v1/products/{productId}` | 상품 조회 | P-2 |
| 1 | GET | `/api/v1/products` | 상품 목록 | P-3 |
| 2 | PATCH | `/api/v1/products/{productId}/price` | 상품 가격 수정 | P-4 |
| 2 | POST | `/api/v1/orders` | 주문 생성 | O-1 |
| 2 | GET | `/api/v1/orders/{orderId}` | 주문 상세 조회 | O-2 |
| 2 | GET | `/api/v1/members/{memberId}/orders` | 회원의 주문 목록 | O-3 |
| 2 | POST | `/api/v1/orders/{orderId}/cancel` | 주문 취소 | O-4 |
| 3 | POST | `/api/v1/auth/login` | 로그인 | A-1 |
| 3 | POST | `/api/v1/auth/reissue` | 토큰 재발급 | A-2 |
| 3 | POST | `/api/v1/auth/logout` | 로그아웃 | A-3 |
| 3 | GET | `/api/v1/members/me` | 내 정보 조회 | A-4 |

- 3단계에서 주문 API는 요청 본문의 `memberId` 대신 로그인 정보를 쓰도록 바뀐다. 회원의 주문 목록도 `/api/v1/members/me/orders`처럼 "내 것"을 보는 주소로 바뀔 수 있다. 3단계 설계 때 정한다.
- 인증 API의 주소와 모양은 3단계에서 세션 vs JWT를 정한 뒤 확정한다.

PATCH는 자원의 일부만 바꿀 때 쓰는 HTTP 메서드다. 전체를 바꿀 때는 PUT을 쓴다.

---

## 2. 회원

### 2-1. 회원 가입 `POST /api/v1/members`

**요청**

```json
{
  "email": "kim@example.com",
  "name": "김철수"
}
```

| 필드 | 타입 | 필수 | 규칙 |
|---|---|---|---|
| email | String | O | 이메일 형식, 100자 이하 |
| name | String | O | 공백만 있으면 안 됨, 50자 이하 |

**응답** `201 Created`

```json
{
  "id": 1,
  "email": "kim@example.com",
  "name": "김철수",
  "createdAt": "2026-12-05T14:30:00"
}
```

**에러**

| 상황 | 상태 | code |
|---|---|---|
| 이미 가입한 이메일 (대소문자만 달라도) | 409 | `MEMBER_EMAIL_DUPLICATED` |
| 입력값 규칙 위반 | 400 | `INVALID_INPUT` |

### 2-2. 회원 조회 `GET /api/v1/members/{memberId}`

**응답** `200 OK`: 회원 가입 응답과 같은 모양.

**에러**

| 상황 | 상태 | code |
|---|---|---|
| 없는 회원 | 404 | `MEMBER_NOT_FOUND` |
| `memberId`가 숫자가 아님 (`/members/abc`) | 400 | `INVALID_INPUT` |

---

## 3. 상품

### 3-1. 상품 등록 `POST /api/v1/products`

**요청**

```json
{
  "name": "기계식 키보드",
  "price": 89000,
  "stockQuantity": 100
}
```

| 필드 | 타입 | 필수 | 규칙 |
|---|---|---|---|
| name | String | O | 공백만 있으면 안 됨, 100자 이하 |
| price | Long | O | 1 이상 |
| stockQuantity | Integer | O | 0 이상 |

**응답** `201 Created`

```json
{
  "id": 1,
  "name": "기계식 키보드",
  "price": 89000,
  "stockQuantity": 100,
  "createdAt": "2026-12-05T14:30:00"
}
```

**에러**

| 상황 | 상태 | code |
|---|---|---|
| 입력값 규칙 위반 | 400 | `INVALID_INPUT` |

### 3-2. 상품 조회 `GET /api/v1/products/{productId}`

**응답** `200 OK`: 상품 등록 응답과 같은 모양.

**에러**

| 상황 | 상태 | code |
|---|---|---|
| 없는 상품 | 404 | `PRODUCT_NOT_FOUND` |
| `productId`가 숫자가 아님 | 400 | `INVALID_INPUT` |

### 3-3. 상품 목록 `GET /api/v1/products?page=0&size=20`

**쿼리 파라미터** (주소 뒤 `?` 다음에 붙는 `이름=값`. 여러 개는 `&`로 잇는다)

| 이름 | 기본값 | 규칙 |
|---|---|---|
| page | 0 | 0부터 센다. 음수면 0으로 본다 |
| size | 20 | 한 페이지 개수. 100을 넘으면 100으로 본다 |

- 정렬은 **최근 등록순(id 내림차순)으로 고정**한다. 1단계에서는 정렬 기준을 바꾸는 기능을 만들지 않는다.
- 잘못된 `page`, `size`는 에러를 내지 않고 위 규칙대로 고쳐서 처리한다.
- 방식은 오프셋 페이징(앞에서부터 N개를 건너뛰고 가져오는 방식)이다. 데이터가 많아지면 느려지는 문제는 2단계 "목록 조회 성능" 이슈에서 재현한다.

**응답** `200 OK`: `PageResponse<ProductResponse>` (ADR-0001 3장)

```json
{
  "content": [
    { "id": 2, "name": "무선 마우스", "price": 35000, "stockQuantity": 50, "createdAt": "2026-12-05T15:00:00" },
    { "id": 1, "name": "기계식 키보드", "price": 89000, "stockQuantity": 100, "createdAt": "2026-12-05T14:30:00" }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 2,
  "totalPages": 1,
  "hasNext": false
}
```

상품이 하나도 없으면 `content`는 빈 배열 `[]`, `totalElements`는 0이다. 에러가 아니다.
