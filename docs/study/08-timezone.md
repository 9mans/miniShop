# 시간대: JVM·MySQL·JDBC를 한 기준으로 맞추기 (`LocalDateTime`)

- 기준: `main` (PR #18 머지 커밋 `e80e4ff`, 이슈 #17). Java 21, Spring Boot 4.2.0, MySQL 8.4
- 앞 주제: [05-docker-compose.md](05-docker-compose.md) 7장(`command`의 `--default-time-zone`), [07-env-config-import.md](07-env-config-import.md)(`application-local.yaml`)

### 이 문서가 다루는 실제 코드

| 파일 | 줄 | 하는 일 |
|---|---|---|
| `order-service/src/main/java/com/minishop/orderservice/OrderServiceApplication.java` | 14 | JVM 시간대를 서울로 (`TimeZone.setDefault`) |
| `order-service/build.gradle` | 42~45 (특히 44) | 테스트 JVM 시간대를 서울로 (`systemProperty 'user.timezone'`) |
| `docker-compose.yml` | 14 | MySQL 시간대를 +09:00으로 (`--default-time-zone`) |
| `order-service/src/test/java/com/minishop/orderservice/TestcontainersConfiguration.java` | 15~20 | 테스트용 MySQL도 같은 옵션 (`withCommand`) |
| `order-service/src/main/resources/application-local.yaml` | 5 | JDBC 연결에 DB 시간대 알려 주기 (`connectionTimeZone=Asia/Seoul`) |
| `order-service/src/test/java/com/minishop/orderservice/TimeZoneIntegrationTest.java` | 1~42 (전체) | 위 설정이 맞는지 확인하는 테스트 2개 |

모두 PR #18에서 들어왔다.

### 이유를 어디서 가져왔나

- [구현 결정 기록 common.md](../design/decisions/common.md)
  - 3번째 항목 "시간대는 JVM, MySQL, JDBC 연결 모두 Asia/Seoul(+09:00)로 맞춘다" (2차 리뷰 P2-6)
  - 4번째 항목 "JVM 시간대는 `main()`에서 정하고, 테스트 JVM은 Gradle `systemProperty`로 정한다"
- [ADR-0001](../design/adr/0001-code-conventions.md) 3장: "날짜·시간은 `LocalDateTime`". [ERD](../design/erd.md) 공통 규칙: 시각 컬럼은 `DATETIME(6)`, `BaseTimeEntity`가 `created_at`·`updated_at`을 채운다 (아직 머지 전인 예정 코드).

이 문서에서 "확인함"은 2026-12-13에 이 컴퓨터에서 실제로 실행해 본 결과다 (13장에 명령이 있다). Java 동작 실험은 레포 밖 임시 폴더의 작은 Java 파일과 `jshell`(Java 코드를 한 줄씩 바로 실행해 보는 JDK 도구)로 했다.

## 목차

0. 한눈에 보기
1. 풀려는 문제: 같은 순간이 9시간 어긋난다
2. 시간대 기초: UTC, +09:00, Asia/Seoul
3. Java의 시간 타입: `LocalDateTime`에는 시간대가 없다
4. 세 곳(JVM, MySQL, JDBC)이 각각 하는 일
5. 왜 Asia/Seoul인가
6. MySQL: `--default-time-zone=+09:00`
7. JDBC 연결: `connectionTimeZone=Asia/Seoul`
8. JVM: `main()`에서 `TimeZone.setDefault`
9. 오타 대비: 조용히 GMT가 되는 문제
10. 테스트 JVM: Gradle `systemProperty`
11. `TimeZoneIntegrationTest` 한 줄씩 읽기
12. 얻는 것, 잃는 것, 다시 볼 때
13. 직접 해 보기
14. 자주 헷갈리는 점

---

## 0. 한눈에 보기

```mermaid
flowchart LR
    subgraph app["order-service (JVM)"]
        jvm["LocalDateTime.now()<br/>← JVM 시간대<br/>main()에서 Asia/Seoul"]
    end
    subgraph db["MySQL 컨테이너"]
        my["NOW(), DEFAULT CURRENT_TIMESTAMP<br/>← MySQL 시간대<br/>--default-time-zone=+09:00"]
    end
    jvm <-->|"JDBC 연결<br/>connectionTimeZone=Asia/Seoul"| my
    test["테스트 JVM<br/>build.gradle systemProperty"] -.->|"같은 기준"| jvm
    tc["테스트용 MySQL<br/>Testcontainers withCommand"] -.->|"같은 기준"| my
```

- 시각을 **만드는 곳**이 두 군데다: 서버(JVM)와 DB(MySQL). 그 둘을 **잇는 통로**(JDBC 연결)가 하나 있다.
- 세 곳 모두 **Asia/Seoul(+09:00)** 로 맞췄다. 테스트용 JVM과 테스트용 MySQL도 같은 기준으로 맞췄다.
- 맞췄는지는 `TimeZoneIntegrationTest`가 확인한다 (11장).

---

## 1. 풀려는 문제: 같은 순간이 9시간 어긋난다

common.md의 "고민한 것"을 풀어 쓰면 이렇다.

> `LocalDateTime`은 시간대 정보 없이 "몇 시 몇 분"만 담는다. 서버가 만든 시각(`LocalDateTime.now()`)과 DB가 만든 시각(`NOW()`, `DEFAULT CURRENT_TIMESTAMP`)의 기준이 다르면, 같은 순간이 9시간 어긋나게 저장된다. Docker와 GitHub Actions는 따로 정하지 않으면 UTC(세계 표준시, 한국보다 9시간 느림)다.

**[설명용]** 한국 시각 낮 12시에 주문이 들어왔다고 하자.

| 누가 시각을 만들었나 | 그곳의 시간대 | 저장된 값 |
|---|---|---|
| 서버가 `LocalDateTime.now()`로 | 서울 | `2026-12-13 12:00` |
| DB가 `NOW()`로 | UTC (Docker 기본값) | `2026-12-13 03:00` |

**같은 순간인데 9시간 차이**가 나게 저장된다. 그러면:
- "오늘 들어온 주문" 같은 조회가 틀린다. 새벽 0~9시 사이 주문은 날짜까지 하루 어긋난다.
- 주문 시각(서버가 채움)과 결제 시각(DB가 채움)을 비교하면 결제가 주문보다 9시간 먼저 일어난 것처럼 보인다.
- 저장된 값에 시간대 정보가 없어서(3장), **나중에 어느 쪽이 맞는지 알아낼 방법이 없다.**

그래서 "어느 기준으로 맞출지"를 정하고, 시각을 만드는 모든 곳을 그 기준으로 맞춰야 한다.

---

## 2. 시간대 기초: UTC, +09:00, Asia/Seoul

| 용어 | 뜻 |
|---|---|
| **UTC** | 세계 표준시. 영국 근처 기준의 시각으로, 전 세계가 "기준 시계"로 쓴다. GMT와 거의 같은 뜻으로 쓰인다 |
| **오프셋**(offset) `+09:00` | UTC보다 몇 시간 빠른지. 한국은 UTC보다 9시간 빠르다. UTC가 03:00이면 한국은 12:00 |
| **지역 시간대 이름** `Asia/Seoul` | "서울에서 쓰는 시각 규칙"의 이름. 오프셋뿐 아니라 **서머타임** 같은 규칙까지 포함한다 |
| **서머타임** | 여름에 시계를 1시간 앞당기는 제도. 미국, 유럽 등은 쓰고 **한국은 쓰지 않는다** |

- `+09:00`은 숫자 하나, `Asia/Seoul`은 규칙 묶음이다. 서머타임이 있는 지역(예: `America/New_York`)은 계절마다 오프셋이 `-05:00`과 `-04:00`으로 바뀐다.
- 한국은 서머타임이 없어서 `Asia/Seoul`은 **1년 내내 `+09:00`** 이다. 그래서 우리 프로젝트에서는 두 표기가 같은 뜻이다 (common.md: "한국은 서머타임이 없어서 둘은 1년 내내 같다"). 6장에서 MySQL에 숫자를 쓴 이유가 이것과 이어진다.

---

## 3. Java의 시간 타입: `LocalDateTime`에는 시간대가 없다

Java 8부터 `java.time` 패키지에 시간 타입이 여럿 있다. **같은 한 순간**을 여러 타입으로 찍어 보면 차이가 보인다 (확인함, `jshell`).

```java
Instant i = Instant.parse("2026-12-13T03:00:00Z");      // UTC 03:00이라는 "한 순간"
LocalDateTime.ofInstant(i, ZoneId.of("Asia/Seoul"));    // → 2026-12-13T12:00
LocalDateTime.ofInstant(i, ZoneId.of("UTC"));           // → 2026-12-13T03:00
i.atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime();   // → 2026-12-13T12:00+09:00
```

| 타입 | 담는 것 | 위 결과 | 비유 |
|---|---|---|---|
| `Instant` | 전 세계 공통의 **한 순간** (UTC 기준, 끝의 `Z`가 UTC 표시) | `2026-12-13T03:00:00Z` | 우주 시계 |
| `LocalDateTime` | 날짜와 시각 **숫자만**. 어느 시간대인지 **모른다** | `12:00` 또는 `03:00` (어느 시간대로 바꿨느냐에 따라) | 벽에 걸린 시계 사진 |
| `OffsetDateTime` | 날짜·시각 + 오프셋 | `2026-12-13T12:00+09:00` | 시계 사진 + "UTC보다 9시간 빠름" 메모 |
| `ZoneId` | 시간대 자체 (`Asia/Seoul`, `UTC`) | | 지역 이름표 |

- **`LocalDateTime`은 "12:00"이라는 숫자만 안다.** 서울의 12시인지 런던의 12시인지 모른다. 그래서 1장처럼 두 곳이 서로 다른 기준으로 `LocalDateTime`을 만들면, 저장된 값만 보고는 되돌릴 수 없다.
- **`LocalDateTime.now()`** 는 "**JVM의 기본 시간대**로 본 지금 시각"을 만든다. 같은 순간에 실행해도 JVM 시간대가 UTC면 `03:00`, 서울이면 `12:00`이 나온다 (8장에서 확인).

### 우리 프로젝트가 `LocalDateTime`을 쓰는 곳

- [ADR-0001](../design/adr/0001-code-conventions.md) 3장 규칙: "날짜·시간은 `LocalDateTime`, JSON에서는 `"2026-12-05T14:30:00"` 모양."
- [ERD](../design/erd.md): 모든 테이블의 `created_at`, `updated_at`(`DATETIME(6)`)을 `BaseTimeEntity`가 채운다. MySQL의 `DATETIME`도 `LocalDateTime`처럼 **시간대 정보 없이** 날짜·시각 숫자만 저장한다.
- 이 코드는 아직 머지 전이다(1단계 첫 엔티티 이슈). 그래서 **엔티티가 생기기 전에** 시간대 기준부터 맞춘 것이 이슈 #17이다.
- `LocalDateTime` 대신 `Instant`나 `OffsetDateTime`을 쓰는 방법도 있다. common.md는 이것을 "해외 사용자나 다른 지역 서버가 생길 때 검토한다"고 미뤄 두었다 (12장).

### 문법 한 줄씩

- `Instant.parse(...)`, `ZoneId.of(...)`, `LocalDateTime.now()`: 모두 **static 메서드**다. `new` 없이 `클래스이름.메서드()`로 불러서 객체를 얻는다 (02 문서 0장 ⑤ "정적 팩토리 메서드").
- `java.time`의 객체는 **바꿀 수 없다**(immutable). `i.atZone(...)`은 `i`를 고치는 게 아니라 **새 객체를 만들어 돌려준다.** 그래서 `.toOffsetDateTime()`처럼 이어서 부를 수 있다 (05 문서 11장 "메서드 체이닝").

---

## 4. 세 곳(JVM, MySQL, JDBC)이 각각 하는 일

| 곳 | 무엇이 그 시간대를 쓰나 | 따로 정하지 않으면 | 우리 설정 |
|---|---|---|---|
| **JVM** (서버 프로그램) | `LocalDateTime.now()`, 로그 시각 | 운영체제 시간대를 따른다. Mac은 서울, Docker·CI는 UTC | `main()`에서 `Asia/Seoul` (8장), 테스트는 Gradle (10장) |
| **MySQL** | `NOW()`, `DEFAULT CURRENT_TIMESTAMP` (DB가 직접 만드는 시각) | 컨테이너의 시간대 = UTC (확인함: 컨테이너 안 `date` → `UTC`) | `--default-time-zone=+09:00` (6장) |
| **JDBC 연결** (Java와 DB 사이 통로) | `Instant`, `Timestamp` 같은 타입을 DB 값으로 바꿀 때 | 드라이버가 정한 기본 동작 | `connectionTimeZone=Asia/Seoul` (7장) |

common.md: "기본값이 UTC인 곳(Docker Compose, Testcontainers, CI)을 전부 바꿔야 한다. **한 곳이라도 빠뜨리면 그 환경에서만 9시간 어긋난다.**"

그래서 실행하는 환경별로도 빠짐없이 맞췄다.

| 환경 | JVM | MySQL |
|---|---|---|
| 내 Mac에서 `bootRun` / IntelliJ ▶ | `main()` | Compose `command` |
| `./gradlew test` | Gradle `systemProperty` | Testcontainers `withCommand` |
| CI (다음 이슈) | Gradle `systemProperty` | Testcontainers `withCommand` |

---

## 5. 왜 Asia/Seoul인가

근거: [common.md](../design/decisions/common.md) 3번째 항목.

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| Asia/Seoul | DB를 조회하거나 로그를 볼 때 한국 시각 그대로 읽힌다. 국내 전용 서비스에서 흔하다. 한국은 서머타임이 없어 시각이 갑자기 1시간 바뀌는 문제도 없다 | 기본값이 UTC인 곳(Docker Compose, Testcontainers, CI)을 전부 바꿔야 한다. 한 곳이라도 빠뜨리면 그 환경에서만 9시간 어긋난다 | **O** |
| UTC | 컨테이너와 CI의 기본값이라 설정할 곳이 적다. 여러 지역에 서버를 두는 서비스의 표준이다 | 사람이 볼 때마다 9시간을 더해야 한다. 응답에 한국 시각을 보여 주려면 변환해야 하는데, `LocalDateTime`에는 변환할 정보가 없다 | X |

- UTC의 단점 마지막 문장이 3장과 이어진다. DB에 UTC 기준 `LocalDateTime`으로 저장하면, 꺼낸 값이 "UTC의 12시"라는 정보가 없어서 "그러니 한국은 21시"로 바꿀 근거가 코드에 없다.
- 이 선택의 대가는 "설정할 곳이 많다"는 것이다. 그래서 6~10장처럼 곳마다 설정하고, 11장 테스트로 확인한다.

---

## 6. MySQL: `--default-time-zone=+09:00`

`docker-compose.yml:14` (Compose의 `command`, [05-docker-compose.md](05-docker-compose.md) 7장)

```yaml
    command:
      - --character-set-server=utf8mb4
      - --collation-server=utf8mb4_0900_ai_ci
      - --default-time-zone=+09:00     # 14줄
```

- MySQL 서버를 켤 때 "기준 시간대는 +09:00"이라고 알려 주는 옵션이다. `NOW()`와 `DEFAULT CURRENT_TIMESTAMP`가 이 기준으로 시각을 만든다.
- 이 옵션은 기본값이 **없다** (확인함, 05 문서 7장: `default-time-zone (No default value)`). 그러면 MySQL은 운영체제(컨테이너)의 시간대를 따른다. 컨테이너 시간대는 UTC다 (확인함: `docker exec minishop-mysql-1 date` → `Sun Dec 13 08:36:58 UTC 2026`, 컨테이너 안 `TZ` 환경 변수 없음).
- 그래서 이 한 줄이 **결과를 실제로 바꾼다.** 앞의 문자셋 두 줄(기본값과 같음)과 다르다.

### 왜 `Asia/Seoul`이 아니라 숫자 `+09:00`인가

common.md: "`Asia/Seoul` 같은 이름은 MySQL 안에 **시간대 표**가 있어야 알아듣지만, 숫자는 표 없이도 동작한다. 한국은 서머타임이 없어서 둘은 1년 내내 같다."

- MySQL이 `Asia/Seoul` 같은 지역 이름을 이해하려면, 지역별 규칙을 담은 표를 MySQL 안에 따로 넣어 줘야 한다. 숫자 오프셋은 그 표 없이도 계산할 수 있다.
- 서머타임이 없으니 "규칙"이 필요 없고, 숫자로 충분하다 (2장).

### 확인한 결과 (common.md에 기록된 값)

```
SELECT @@global.time_zone, @@session.time_zone, NOW();
→ +09:00 | +09:00 | 2026-12-07 19:06:09   (실행한 한국 시각과 같음)
```

- `@@global.time_zone`: 서버 전체의 기준 시간대. `@@session.time_zone`: 지금 접속한 연결의 시간대. 둘 다 `+09:00`이다.
- 이 SQL을 직접 실행하려면 root 비밀번호가 필요해서, 이 문서를 쓰면서는 다시 실행하지 않았다. 대신 11장의 테스트가 같은 것을 확인한다.

### 테스트용 MySQL도 같은 옵션

`TestcontainersConfiguration.java:15-20`

```java
return new MySQLContainer(DockerImageName.parse("mysql:8.4"))
        .withCommand(
                "--character-set-server=utf8mb4",
                "--collation-server=utf8mb4_0900_ai_ci",
                "--default-time-zone=+09:00"      // Compose와 같은 옵션
        );
```

common.md: "테스트용 MySQL: Testcontainers의 `withCommand`에 Compose와 같은 옵션을 준다. **없으면 테스트에서만 UTC가 된다.**" Testcontainers가 띄우는 MySQL도 컨테이너라서 기본이 UTC이기 때문이다.

---

## 7. JDBC 연결: `connectionTimeZone=Asia/Seoul`

`application-local.yaml:5`

```yaml
    url: jdbc:mysql://localhost:3306/${MYSQL_DATABASE}?connectionTimeZone=Asia/Seoul
```

### 주소 읽는 법

```
jdbc:mysql://localhost:3306/minishop?connectionTimeZone=Asia/Seoul
└─┬─┘└─┬─┘   └───┬────┘└┬─┘ └──┬───┘ └──────────┬──────────────┘
 JDBC  MySQL   호스트   포트  DB 이름    ? 뒤는 드라이버 옵션 (이름=값, 여러 개면 &로 잇는다)
```

- **JDBC**: Java가 DB에 접속하는 표준 방법. **드라이버**(`mysql-connector-j`, ADR-0007)가 그 방법을 MySQL에 맞게 구현한다.
- `?` 뒤는 그 드라이버에게 주는 옵션이다. 웹 주소의 `?page=1` 같은 모양이다.

### 하는 일 (common.md)

> 드라이버에게 DB의 시간대를 알려 줘서, JVM 시간대와 상관없이 `Instant`·`Timestamp` 같은 타입의 변환이 맞게 한다. `LocalDateTime`은 변환 없이 숫자 그대로 저장된다.

풀어 쓰면:
- `Instant`처럼 "**한 순간**"을 담은 타입을 DB의 `DATETIME`(시간대 없는 숫자)으로 저장하려면, "어느 시간대의 숫자로 바꿀지" 정해야 한다. 드라이버는 이 옵션을 보고 "DB는 서울 기준"이라고 알고 바꾼다.
- `LocalDateTime`은 원래 숫자만 있으니 **바꿀 것이 없다.** 그대로 저장된다. 그래서 우리처럼 `LocalDateTime`만 쓰면 이 옵션이 직접 일하는 경우는 적다. 대신 나중에 `Instant`를 쓰는 코드가 생겨도 어긋나지 않게 미리 맞춰 둔 것이다.
- **직접 확인하지 않았다.** `Instant`를 저장하는 코드가 아직 없다. 위 설명은 common.md의 기록이다.

---

## 8. JVM: `main()`에서 `TimeZone.setDefault`

`OrderServiceApplication.java:12-16`

```java
public static void main(String[] args) {

    TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of("Asia/Seoul")));   // 14줄
    SpringApplication.run(OrderServiceApplication.class, args);           // 15줄
}
```

### 한 조각씩 (안쪽부터)

| 조각 | 뜻 |
|---|---|
| `ZoneId.of("Asia/Seoul")` | `java.time`의 시간대 객체를 만든다. **모르는 이름이면 그 자리에서 예외**가 난다 (9장) |
| `TimeZone.getTimeZone(ZoneId)` | 옛 시간대 클래스(`java.util.TimeZone`, Java 1.1부터 있던 것)로 바꾼다. `setDefault`가 이 타입을 받기 때문이다 |
| `TimeZone.setDefault(...)` | **JVM 전체의 기본 시간대**를 바꾼다. 이후 `LocalDateTime.now()`, 로그 시각이 모두 이 기준이 된다 |

- `java.time.ZoneId`(새 것)와 `java.util.TimeZone`(옛 것)이 둘 다 나오는 이유: 기본 시간대를 바꾸는 메서드는 옛 클래스에만 있다. 이름 검사는 새 클래스가 더 엄격하다. 그래서 "새 것으로 만들고 → 옛 것으로 바꿔 → 설정"하는 모양이 됐다 (9장).
- **15줄보다 앞**에 있는 게 중요하다. 스프링이 시작하기 전에 정해야 스프링이 찍는 첫 로그부터 서울 시각이다 (common.md: "둘 다 스프링이 시작하기 전에 정해진다").

### 고른 방법과 고르지 않은 방법 (common.md 4번째 항목)

| 방법 | 장점 | 단점 | 고름 |
|---|---|---|---|
| `main()`에서 `SpringApplication.run` 앞에 `TimeZone.setDefault` + Gradle `test`에 `systemProperty 'user.timezone', 'Asia/Seoul'` | 둘 다 스프링이 시작하기 전에 정해진다. 실행 경로는 `main` 한 곳, 테스트는 `build.gradle` 한 곳이다 | 두 곳을 관리해야 한다. test 옵션을 빠뜨리면 CI에서만 테스트가 UTC가 된다 | **O** |
| `@PostConstruct` 메서드에서 `TimeZone.setDefault` | 한 곳만 고치면 테스트까지 덮는다. 국내 블로그에 가장 흔하다 | 스프링이 절반쯤 뜬 뒤에 바뀌어서, 그 전에 찍힌 로그나 먼저 만들어진 객체는 예전 시간대를 쓴다. JVM 전체 설정을 빈 하나가 바꾸는 구조라 원인을 찾기 어렵다 | X |
| JVM 실행 옵션 `-Duser.timezone=Asia/Seoul`만 쓰기 | JVM이 켜지는 순간부터 정해져서 가장 확실하다. 코드를 건드리지 않는다 | `bootRun`, `test`, IntelliJ, 운영 실행 명령마다 넣어야 해서 한 곳을 빠뜨리기 쉽다. IntelliJ ▶는 Gradle을 거치지 않는다 | X |

- `@PostConstruct`: 빈이 만들어진 **직후** 한 번 실행할 메서드에 붙이는 어노테이션. "스프링이 절반쯤 뜬 뒤"라는 말은, [06-spring-profiles-qna.md](06-spring-profiles-qna.md) Q1의 ⑤(빈 생성) 단계 **도중**이라는 뜻이다. 그 전에 찍힌 로그와 먼저 만들어진 빈은 예전 시간대를 쓴다.
- `-Duser.timezone=...`: `java` 명령에 `-D이름=값`으로 주는 **시스템 속성**(JVM에 넘기는 설정 값)이다. `user.timezone`이 JVM 기본 시간대를 정하는 속성이다.

### 확인한 결과 (확인함)

운영체제 시간대를 UTC로 바꿔 실행했다. 명령 앞의 `TZ=UTC`는 "이 명령 한 번만 운영체제 시간대를 UTC로" 라는 뜻이다.

| 실행 | 결과 |
|---|---|
| 레포 밖 작은 Java 프로그램, Mac 기본 | `Asia/Seoul 2026-12-13T17:37:05` |
| 같은 프로그램, `TZ=UTC` | `UTC 2026-12-13T08:37:05` ← 같은 순간인데 9시간 차이 |
| 같은 프로그램, `TZ=UTC` + `-Duser.timezone=Asia/Seoul` | `Asia/Seoul 2026-12-13T17:37:05` |
| **order-service**, `TZ=UTC ./gradlew bootRun` | 로그 시각 `2026-12-13T17:37:19.723+09:00` ← `main()`의 설정 덕분에 서울 시각 |

- common.md에도 같은 확인이 있다: "`TZ=UTC ./gradlew bootRun`에서도 로그 시각이 `...+09:00`으로 찍혔다. 같은 조건에서 설정 없는 Java 프로그램은 `UTC`를 출력했다."
- Docker와 CI가 바로 `TZ=UTC` 상황이다 (4장). 그래서 Mac에서는 설정이 없어도 우연히 맞고, **Docker와 CI에서만** 틀린다.

---

## 9. 오타 대비: 조용히 GMT가 되는 문제

common.md: "`TimeZone.getTimeZone("Asia/Seoul")`처럼 글자를 바로 주면, `"Asia/seoul"` 같은 오타가 나도 **오류 없이 GMT**가 된다. 그래서 `TimeZone.getTimeZone(ZoneId.of("Asia/Seoul"))`로 써서, 모르는 이름이면 그 자리에서 실패하게 했다."

직접 해 봤다 (확인함, `jshell`). `s` 하나를 소문자로 틀렸다.

| 코드 | 결과 |
|---|---|
| `TimeZone.getTimeZone("Asia/seoul")` | `GMT` ← **오류 없이** 엉뚱한 시간대 |
| `ZoneId.of("Asia/seoul")` | `ZoneRulesException: Unknown time-zone ID: Asia/seoul` ← 그 자리에서 실패 |
| `TimeZone.getTimeZone(ZoneId.of("Asia/Seoul"))` | `Asia/Seoul` |

- "조용히 틀리는 것"이 가장 위험하다. GMT가 되면 서버는 멀쩡히 뜨고, 9시간 어긋난 데이터가 쌓인 뒤에야 알게 된다.
- `ZoneId.of`로 감싸면 오타가 있을 때 **서버가 시작하자마자 멈춘다.** 바로 알 수 있다.

### Gradle의 `user.timezone` 오타는 JVM이 잡지 않는다

`-Duser.timezone`(10장의 Gradle 설정이 결국 이것)에 오타를 내 봤다 (확인함).

| 실행 | 결과 |
|---|---|
| `TZ=UTC java -Duser.timezone=Asia/seoul ...` (CI와 같은 조건) | `GMT` |
| `java -Duser.timezone=Asia/seoul ...` (Mac) | `GMT+09:00` |

- 둘 다 **오류 없이** 시작한다. Mac에서는 우연히 `+09:00`이라 시각까지 맞아 보인다.
- 그래서 common.md: "Gradle의 `user.timezone` 오타는 JVM이 잡아 주지 않는다. 그래서 `TimeZoneIntegrationTest`의 `systemDefaultZone_testJvm_isAsiaSeoul`로 테스트 JVM의 시간대를 확인한다." 이 테스트는 시간대가 정확히 `Asia/Seoul`인지 비교하니, `GMT`나 `GMT+09:00`이면 실패한다 (11장).

---

## 10. 테스트 JVM: Gradle `systemProperty`

### 왜 `main()`만으로는 부족한가

common.md: "`@SpringBootTest` 테스트는 **`main()`을 거치지 않고** 스프링을 띄운다."

- `@SpringBootTest`는 테스트 도구가 직접 스프링 컨테이너를 만든다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 11장). `OrderServiceApplication.main()`은 불리지 않는다.
- 그래서 8장의 `TimeZone.setDefault`가 테스트에서는 실행되지 않는다. 테스트 JVM은 따로 맞춰야 한다.

### `build.gradle:42-45`

```groovy
tasks.named('test') {
    useJUnitPlatform()
    systemProperty 'user.timezone', 'Asia/Seoul'      // 44줄 (PR #18)
}
```

- Groovy 문법은 [01-gradle.md](01-gradle.md)의 3가지 모양 그대로다.
  - `tasks.named('test') { ... }`: "`test` 태스크의 설정을 이 블록 안에서 바꿔라." `{ }` 블록 모양이다.
  - `systemProperty 'user.timezone', 'Asia/Seoul'`: 괄호를 생략한 메서드 호출이다. `systemProperty('user.timezone', 'Asia/Seoul')`과 같다.
- 뜻: "테스트를 돌리는 JVM을 켤 때 `-Duser.timezone=Asia/Seoul`을 붙여라." 8장 표의 세 번째 방법(JVM 실행 옵션)을 **테스트에만** 쓴 것이다.
- JVM이 켜지는 순간 정해지니, 스프링이 뜨기 전부터 서울이다.

### 확인한 결과 (확인함)

운영체제 시간대를 UTC로 주고 테스트를 돌렸다 (CI와 같은 조건).

```bash
TZ=UTC ./gradlew test --tests 'com.minishop.orderservice.TimeZoneIntegrationTest' --rerun-tasks
```

결과: 2개 테스트 모두 통과 (`2 tests 0 failures`).
- `테스트 jvm의 기본 시간대는 asia/seoul 이다` ✅
- `db의 now()와 서버의 localdatatime.now()는 1분 안으로 같다` ✅

### 이 설정의 약점 (common.md "잃는 것")

- "Mac은 원래 서울이라 test 옵션을 빼도 테스트가 통과한다. 이 옵션이 실제로 일하는 곳은 UTC인 CI뿐이라, **로컬에서는 빠진 것을 알기 어렵다.**"
- "`main()`도 Gradle `test`도 거치지 않는 실행 방법이 생기면(예: IntelliJ가 테스트를 Gradle 없이 직접 실행하도록 설정) 그 경로에는 적용되지 않는다."

---

## 11. `TimeZoneIntegrationTest` 한 줄씩 읽기

`order-service/src/test/java/com/minishop/orderservice/TimeZoneIntegrationTest.java` (PR #18)

```java
@Import(TestcontainersConfiguration.class)     // 17: 테스트용 MySQL 빈을 넣는다 (6장의 withCommand 포함)
@SpringBootTest                                // 18: 스프링 전체를 띄우는 통합 테스트
class TimeZoneIntegrationTest {

    @Autowired                                 // 21: 스프링이 빈을 이 필드에 넣어 준다
    private JdbcTemplate jdbcTemplate;         // 22: SQL을 직접 실행하는 도구

    @Test
    @DisplayName("테스트 jvm의 기본 시간대는 asia/seoul 이다")
    void systemDefaultZone_testJvm_isAsiaSeoul() {
        ZoneId zoneId = ZoneId.systemDefault();                       // 27: JVM 기본 시간대

        assertThat(zoneId).isEqualTo(ZoneId.of("Asia/Seoul"));        // 29: 정확히 Asia/Seoul인가
    }

    @Test
    @DisplayName("db의 now()와 서버의 localdatatime.now()는 1분 안으로 같다")
    void now_dbAndServer_withinOneMinute() {

        LocalDateTime serverNow = LocalDateTime.now();                                       // 36: 서버(JVM)의 지금

        LocalDateTime dbNow = jdbcTemplate.queryForObject("SELECT NOW()", LocalDateTime.class);   // 38: DB의 지금

        assertThat(dbNow).isCloseTo(serverNow, within(1, ChronoUnit.MINUTES));               // 40: 1분 안인가
    }
}
```

### 첫 번째 테스트: 테스트 JVM이 서울인가

- `ZoneId.systemDefault()`: JVM 기본 시간대를 돌려주는 static 메서드.
- `isEqualTo(ZoneId.of("Asia/Seoul"))`: **정확히 같아야** 통과한다. 그래서 9장의 오타(`GMT`, `GMT+09:00`)를 잡는다. `GMT+09:00`은 시각은 같아도 `Asia/Seoul`과 다른 객체라 실패한다.
- 이 테스트가 지키는 것: 10장의 Gradle 설정.

### 두 번째 테스트: 서버와 DB가 같은 기준인가

- `jdbcTemplate.queryForObject("SELECT NOW()", LocalDateTime.class)`:
  - `JdbcTemplate`: 스프링이 주는 "SQL 한 줄을 실행하고 결과를 Java 값으로 받는" 도구다. JPA 없이 SQL을 직접 쓸 때 쓴다. 우리는 `spring-boot-starter-data-jpa`를 통해 이미 갖고 있다.
  - `queryForObject(SQL, 타입)`: 결과가 **한 줄, 한 칸**일 때 쓴다. 그 값을 두 번째 인자의 타입으로 바꿔 돌려준다.
  - `LocalDateTime.class`: "`LocalDateTime` 타입"이라는 정보를 값으로 넘기는 문법(**클래스 리터럴**)이다. "이 타입으로 바꿔 달라"고 알려 준다.
- `isCloseTo(serverNow, within(1, ChronoUnit.MINUTES))`: AssertJ 문법으로 "두 시각의 차이가 1분 이내인가"를 본다.
  - 왜 "같다"가 아니라 "1분 이내"인가: 36줄과 38줄은 아주 조금 다른 순간에 실행된다. 정확히 같을 수 없으니 여유를 둔다.
  - 시간대가 어긋나면 차이가 **9시간**이라 1분 여유로는 절대 통과하지 못한다.
- 이 테스트가 지키는 것: JVM(10장)과 MySQL(6장의 `withCommand`)이 **같은 기준**인지. 어느 한쪽이 UTC로 돌아가면 실패한다.

### 문법과 규칙 메모

- `assertThat`, `within`은 파일 위쪽의 `import static org.assertj.core.api.Assertions.assertThat;`로 가져왔다. **static import**는 "클래스 이름 없이 static 메서드 이름만으로 부르겠다"는 뜻이다. 그래서 `Assertions.assertThat(...)` 대신 `assertThat(...)`이라고 쓴다.
- `@Autowired` 필드 주입: 메인 코드는 생성자 주입이 규칙이다 ([ADR-0001](../design/adr/0001-code-conventions.md) 5장). 이 테스트는 필드에 `@Autowired`를 붙여 받았다. 테스트 클래스는 스프링이 아니라 JUnit이 객체를 만들어서, 필드 주입을 흔히 쓴다.
- 메서드 이름 `{메서드}_{상황}_{결과}`, `@DisplayName` 한글 문장은 ADR-0001 7장 규칙을 따랐다. 같은 장의 `// given // when // then` 주석은 이 테스트에 없다. (ADR-0001 5장은 "테스트의 given/when/then 주석은 지킨다"고 적고 있다. 리뷰에서 다룰 일이라 여기서는 사실만 적는다.)

---

## 12. 얻는 것, 잃는 것, 다시 볼 때

근거: [common.md](../design/decisions/common.md) 3·4번째 항목.

### 얻는 것

- 서버와 DB가 만든 시각이 같다. DB 확인: `+09:00 | +09:00 | 2026-12-07 19:06:09`. 테스트: `now_dbAndServer_withinOneMinute`.
- 모든 실행 경로와 테스트가 서울 시각을 쓴다. `TZ=UTC ./gradlew bootRun`에서도 로그가 `+09:00`이다 (8장에서 다시 확인함).

### 잃는 것

- 새 환경(CI, 배포)이 생길 때마다 시간대를 맞춰야 하고, 빠뜨리면 그 환경에서만 문제가 난다.
- 나중에 해외 서비스로 커지면 UTC로 바꾸는 일이 커진다. 이미 저장된 데이터의 변환까지 해야 한다.
- 테스트의 Gradle 옵션은 Mac에서는 빠져도 통과해서, 빠진 것을 알기 어렵다 (10장).
- `main()`도 Gradle도 거치지 않는 실행 방법에는 적용되지 않는다 (10장).

### 다시 볼 때

- 해외 사용자나 다른 지역 서버가 생길 때: UTC와 `Instant`/`OffsetDateTime` 전환을 검토한다. 큰 결정이라 ADR로 남긴다.
- CI를 만들 때(다음 이슈): Gradle 테스트 옵션과 Testcontainers 설정으로 테스트는 맞지만, CI에 다른 컨테이너가 추가되면 시간대를 확인한다.
- payment-service가 시각을 기록하게 될 때: 같은 방식(`main()` + Gradle)으로 맞춘다. 지금 payment-service에는 시간대 설정이 없다.
- 서버를 Docker 이미지로 만들 때: 이미지에 `TZ` 환경 변수나 `-Duser.timezone`을 넣는 방법과 다시 비교한다.

---

## 13. 직접 해 보기

### 운영체제 시간대를 UTC로 바꿔 서버 띄우기 (`order-service` 폴더)

```bash
TZ=UTC ./gradlew bootRun --args='--spring.main.web-application-type=none'
```

- `TZ=UTC`: 이 명령 한 번만 운영체제 시간대를 UTC로 준다. Docker·CI와 같은 조건을 흉내 낸다.
- `--spring.main.web-application-type=none`: 웹 서버 없이 띄워서, 시작이 끝나면 스스로 종료하게 한다 ([06-spring-profiles.md](06-spring-profiles.md) 12장).
- 결과 (확인함): 로그 맨 앞 시각이 `...+09:00`으로 찍힌다. `main()`의 설정이 운영체제의 UTC를 이겼다.

### 운영체제 시간대를 UTC로 바꿔 시간대 테스트 돌리기 (`order-service` 폴더)

```bash
TZ=UTC ./gradlew test --tests 'com.minishop.orderservice.TimeZoneIntegrationTest' --rerun-tasks
```

- `--tests '클래스 이름'`: 그 테스트 클래스만 돌린다.
- `--rerun-tasks`: 지난번 결과를 재사용하지 말고 **다시** 돌린다. Gradle은 바뀐 게 없으면 테스트를 건너뛰기 때문에 붙였다.
- 결과 (확인함): `BUILD SUCCESSFUL`. 결과 파일(`build/test-results/test/TEST-...TimeZoneIntegrationTest.xml`)에 `tests="2" failures="0"`.
- Docker가 켜져 있어야 한다 (Testcontainers가 MySQL을 띄운다).

### 오타가 조용히 GMT가 되는지 보기 (`jshell`)

```bash
jshell
```

- `jshell`: Java 코드를 한 줄씩 바로 실행해 보는 JDK 도구. 끝낼 때는 `/exit`.

`jshell>` 프롬프트에서 한 줄씩 친다.

```java
java.util.TimeZone.getTimeZone("Asia/seoul").getID()
java.time.ZoneId.of("Asia/seoul")
```

- 결과 (확인함): 첫 줄은 `"GMT"`, 둘째 줄은 `ZoneRulesException: Unknown time-zone ID: Asia/seoul`.

### MySQL 컨테이너의 운영체제 시간대 보기

```bash
docker exec minishop-mysql-1 date
```

- `docker exec 컨테이너 명령`: 실행 중인 컨테이너 **안에서** 명령을 실행한다. `date`는 지금 시각과 시간대를 출력한다.
- 결과 (확인함): `... UTC 2026`. 컨테이너 자체는 UTC다. 그래서 MySQL에 `--default-time-zone`을 따로 줬다 (6장).

---

## 14. 자주 헷갈리는 점

- **`LocalDateTime`에 시간대가 들어 있나?** → 없다. 날짜·시각 숫자만 있다. 그래서 만든 곳의 시간대가 다르면 되돌릴 수 없다 (3장).
- **Mac에서는 설정이 없어도 잘 되던데?** → Mac은 원래 서울이라 우연히 맞는다. Docker와 CI(UTC)에서만 9시간 어긋난다 (8장). 테스트의 Gradle 옵션도 그래서 Mac에서는 빠져도 모른다 (10장).
- **`main()`에서 정했는데 테스트는 왜 따로?** → `@SpringBootTest`는 `main()`을 거치지 않는다 (10장).
- **`Asia/Seoul`과 `+09:00`은 같은가?** → 한국은 서머타임이 없어서 1년 내내 같다. 다만 MySQL은 지역 이름을 알아들으려면 시간대 표가 필요해서 숫자를 썼다 (2장, 6장).
- **`TimeZone.getTimeZone(ZoneId.of(...))`는 왜 두 번 감싸나?** → `setDefault`는 옛 클래스(`TimeZone`)를 받고, 오타 검사는 새 클래스(`ZoneId`)가 엄격하기 때문이다 (8장, 9장).
- **시간대 오타가 나면 서버가 멈추나?** → `ZoneId.of`로 쓴 `main()`은 멈춘다. `TimeZone.getTimeZone("문자열")`이나 `-Duser.timezone`은 **조용히 GMT**가 된다 (9장).
- **`connectionTimeZone`은 `LocalDateTime`도 바꾸나?** → 아니다. `LocalDateTime`은 숫자 그대로 저장된다. `Instant`·`Timestamp` 같은 타입의 변환에 쓰인다 (7장, common.md 기록이고 직접 확인하지는 않았다).
- **결제 서버(payment-service)도 서울 시각인가?** → 지금은 설정이 없다. 시각을 기록하게 되면 같은 방식으로 맞춘다 (12장).
