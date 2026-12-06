# ERD (테이블 설계)

- 작성일: 2026-12-05
- DB: MySQL 8.4 (order-service만 사용)
- 관련 문서: [요구사항](requirements.md), [API 명세](api-spec.md), [코드 컨벤션 ADR-0001](adr/0001-code-conventions.md)

ERD(Entity Relationship Diagram)는 테이블과 테이블 사이의 관계를 그린 그림이다.

## 1. 전체 관계도

```mermaid
erDiagram
    members ||--o{ orders : "주문한다"
    orders ||--|{ order_items : "담는다"
    products ||--o{ order_items : "주문된다"

    members {
        bigint id PK
        varchar email UK "대소문자만 다른 이메일도 중복"
        varchar name
        datetime created_at
        datetime updated_at
    }
    products {
        bigint id PK
        varchar name
        bigint price "원 단위"
        int stock_quantity "재고 수량"
        datetime created_at
        datetime updated_at
    }
    orders {
        bigint id PK
        bigint member_id FK
        varchar status "ORDERED, CANCELED"
        bigint total_price "원 단위"
        datetime created_at "주문 시각"
        datetime updated_at
    }
    order_items {
        bigint id PK
        bigint order_id FK
        bigint product_id FK
        bigint order_price "주문 순간의 상품 가격"
        int quantity
        datetime created_at
        datetime updated_at
    }
```

**관계 읽는 법**

| 기호 | 뜻 | 이 ERD에서 |
|---|---|---|
| `\|\|--o{` | 하나 : 0개 이상 | 회원 한 명은 주문이 없을 수도, 여러 개일 수도 있다 |
| `\|\|--\|{` | 하나 : 1개 이상 | 주문 하나에는 주문 상품이 반드시 1개 이상 있다 |

**그림의 약어**
- PK(기본 키, Primary Key): 행 하나를 다른 행과 구분하는 값. 여기서는 `id`
- FK(외래 키, Foreign Key): 다른 테이블의 행을 가리키는 값. 예: `orders.member_id`는 `members.id`를 가리킨다
- UK(유니크 키, Unique Key): 같은 값이 두 번 들어갈 수 없는 컬럼

**만드는 단계**

| 테이블 | 단계 |
|---|---|
| `members`, `products` | 1단계 |
| `orders`, `order_items` | 2단계 |

## 2. 테이블 상세

공통 규칙 (ADR-0001)
- 테이블은 복수형 snake_case(단어를 소문자와 밑줄로 잇는 방식, 예: `order_items`), PK는 `id`(`BIGINT AUTO_INCREMENT`: 행을 넣을 때마다 DB가 번호를 1씩 늘려 붙인다), FK 컬럼은 `{참조 테이블 단수형}_id`.
- 모든 테이블에 `created_at`, `updated_at`이 있다. JPA Auditing(엔티티를 저장·수정할 때 시각을 자동으로 채워 주는 JPA 기능, `BaseTimeEntity`)이 자동으로 채운다.
- 시각 컬럼은 `DATETIME(6)`. 괄호 안의 6은 초 아래 6자리(마이크로초)까지 저장한다는 뜻이다. Java의 `LocalDateTime`은 초 아래 자리까지 갖고 있어서, 자릿수를 맞추지 않으면 저장할 때 초 아래 자리가 사라져서 "저장한 값과 다시 읽은 값이 다른" 일이 생긴다.
- 문자셋은 `utf8mb4`(한글과 이모지까지 저장할 수 있는 MySQL 문자셋).

### members (회원) - 1단계

| 컬럼 | 타입 | NULL | 설명 |
|---|---|---|---|
| id | BIGINT | X | PK |
| email | VARCHAR(100) | X | 이메일. 유니크 |
| name | VARCHAR(50) | X | 이름 |
| created_at | DATETIME(6) | X | 가입 시각 |
| updated_at | DATETIME(6) | X | 수정 시각 |

- 유니크 제약: `uk_members_email (email)`
- 3단계에서 비밀번호 컬럼(`password`, 해시값(원래 값으로 되돌릴 수 없게 바꾼 값) 저장)을 Flyway(테이블 변경 SQL을 버전 번호가 붙은 파일로 관리하는 도구)로 추가한다. 이미 가입한 회원의 비밀번호를 어떻게 채울지도 그때 정한다. Refresh Token 같은 인증 데이터를 어디에 저장할지도 3단계에서 정한다.
- 대소문자만 다른 이메일을 같은 이메일로 보는 규칙을 어떻게 지킬지는 1단계 이슈에서 정한다. (MySQL과 H2(테스트용으로 많이 쓰는 메모리 DB)가 이 부분에서 다르게 동작하는데, 이 차이를 1단계 테스트 전략 이슈에서 재현한다.)

### products (상품) - 1단계

| 컬럼 | 타입 | NULL | 설명 |
|---|---|---|---|
| id | BIGINT | X | PK |
| name | VARCHAR(100) | X | 상품 이름 |
| price | BIGINT | X | 가격 (원). 1 이상 |
| stock_quantity | INT | X | 재고 수량. 0 이상 |
| created_at | DATETIME(6) | X | 등록 시각 |
| updated_at | DATETIME(6) | X | 수정 시각 |

### orders (주문) - 2단계

| 컬럼 | 타입 | NULL | 설명 |
|---|---|---|---|
| id | BIGINT | X | PK |
| member_id | BIGINT | X | 주문한 회원. FK → `members.id` |
| status | VARCHAR(20) | X | 주문 상태. enum(정해진 값 몇 개만 가질 수 있는 Java 타입) 이름을 문자로 저장 (`ORDERED`, `CANCELED`) |
| total_price | BIGINT | X | 총 주문 금액 (원) |
| created_at | DATETIME(6) | X | 주문 시각 |
| updated_at | DATETIME(6) | X | 수정 시각 (취소 등) |

- FK 제약: `fk_orders_members (member_id → members.id)`
- 인덱스(책의 찾아보기처럼 원하는 행을 빨리 찾게 해 주는 DB 자료)는 2단계 "목록 조회 성능" 이슈에서 실행 계획(EXPLAIN: DB가 쿼리를 어떤 순서와 방법으로 실행할지 보여 주는 정보)을 보고 정한다. 처음부터 정답 인덱스를 넣지 않는다.

### order_items (주문 상품) - 2단계

| 컬럼 | 타입 | NULL | 설명 |
|---|---|---|---|
| id | BIGINT | X | PK |
| order_id | BIGINT | X | FK → `orders.id` |
| product_id | BIGINT | X | FK → `products.id` |
| order_price | BIGINT | X | 주문한 순간의 상품 가격 (원) |
| quantity | INT | X | 주문 수량. 1 이상 |
| created_at | DATETIME(6) | X | |
| updated_at | DATETIME(6) | X | |

- FK 제약: `fk_order_items_orders`, `fk_order_items_products`

## 3. 설계하면서 정한 것

### 재고를 `products` 테이블의 컬럼으로 둔다
- 상품과 재고가 1:1이라 같은 테이블에 두는 것이 가장 단순하다.
- 대안: 재고 전용 테이블(`stocks`)을 따로 두기. 상품 정보 수정과 재고 차감이 같은 행을 두고 다투지 않는다는 장점이 있다.
- 4단계 "재고 동시 차감" 문제를 다룰 때 이 결정을 다시 검토한다.

### 주문 상품에 가격을 따로 저장한다 (`order_items.order_price`)
- `products.price`만 보고 주문 금액을 계산하면, 상품 가격이 바뀌는 순간 지난 주문의 금액까지 바뀌어 보인다.
- 그래서 주문하는 순간의 가격을 복사해 둔다. 이런 저장 방식을 "스냅샷"이라고 부른다.

### `orders.total_price`를 저장한다
- `order_items`의 가격 × 수량을 매번 더해서 계산할 수도 있다. 하지만 주문 목록을 보여 줄 때마다 주문 상품까지 읽어야 해서, 목록 조회가 무거워진다.
- 주문을 만들 때 한 번 계산해서 저장한다. 값이 두 곳에 있으니, 주문을 만드는 코드에서 둘을 맞춰야 한다는 비용이 있다.

### FK 제약을 건다
- FK 제약을 걸면, 없는 회원 ID로 주문을 저장하려 할 때 DB가 막아 준다.
- 국내 실무에서는 운영(실제 서비스를 돌리고 관리하는 일) 편의(데이터 이전, 테이블 분리) 때문에 FK 제약을 일부러 걸지 않는 회사도 많다. 이 프로젝트는 데이터 정합성(데이터끼리 서로 어긋나지 않는 상태)을 DB에서도 지키는 쪽을 택한다. 면접에서 이 차이를 질문받을 수 있다.

### 나중에 바뀔 것
- 3단계 인증을 붙일 때 `members`에 비밀번호 컬럼이 생기고, 인증 데이터 테이블이 생길 수 있다.
- 5단계 결제를 붙일 때 주문 상태가 늘어나고(결제 대기, 결제 완료, 결제 실패 등), 결제 관련 컬럼이나 테이블이 생긴다. 그때 이 문서를 고친다.
- 테이블 변경은 Flyway 파일(`V{번호}__{설명}.sql`)을 새로 추가해서 한다.
