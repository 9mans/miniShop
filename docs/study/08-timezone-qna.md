# 시간대 질문과 답변

- 날짜: 2026-12-13
- 주제 문서: [08-timezone.md](08-timezone.md)
- 기준: `main` (PR #18 머지 커밋 `e80e4ff`)
- 질문과 답은 이 문서에만 남기고 본문은 바꾸지 않는다 ([progress.md](progress.md) "진행 방식 메모").

## 본문 반영 후보

| 질문 | 상태 |
|---|---|
| Q1. `java.time.ZoneId`와 `java.util.TimeZone`을 같이 쓰는 이유 | 본문에 반영하지 않음. 답은 이 문서에 남긴다 |

---

## Q1. `java.time`의 `ZoneId`와 `java.util.TimeZone`을 같이 쓰는 이유가 뭐야 (2026-12-13)

> 원래 질문: "java.time.zone과 java.util.TimeZone 을 같이 쓰는 이유가 머야"

대상 코드: `OrderServiceApplication.java:14`

```java
TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of("Asia/Seoul")));
```

**한 줄 답:** 각자 잘하는 일이 다르다. **`ZoneId`는 이름이 맞는지 엄격하게 검사**하고, **`TimeZone`에만 JVM 기본 시간대를 바꾸는 메서드가 있다.** 그래서 "`ZoneId`로 검사해서 만들고 → `TimeZone`으로 바꿔서 → 설정"하는 모양이 됐다.

### 1. 두 클래스는 세대가 다르다

| | `java.util.TimeZone` | `java.time.ZoneId` |
|---|---|---|
| 언제 생겼나 | Java 1.1 (오래된 날짜·시간 API: `Date`, `Calendar`와 한 묶음) | Java 8 (새 날짜·시간 API `java.time`: `LocalDateTime`, `Instant`와 한 묶음) |
| 모르는 이름을 주면 | **오류 없이 `GMT`** 를 돌려준다 | **예외**(`ZoneRulesException`)를 던진다 |
| JVM 기본 시간대 바꾸기 | `TimeZone.setDefault(...)` **있음** | **없음** (읽는 `systemDefault()`만 있다) |

- Java 8에서 새 API를 만들면서 옛 API를 없애지 않았다. 옛 코드가 깨지면 안 되기 때문이다. 그래서 지금도 둘이 같이 있고, 둘 사이를 오가는 다리 메서드가 있다: `TimeZone.getTimeZone(ZoneId)`(새 → 옛), `timeZone.toZoneId()`(옛 → 새).
- `ZoneId`에 "기본 시간대 바꾸기"가 없는 것은 JDK 21의 `ZoneId` 클래스 목록을 `javap`(클래스 내용을 보여 주는 JDK 도구)로 열어 확인했다 (확인함). static 메서드는 `systemDefault()`, `of(...)`, `ofOffset(...)`, `from(...)`, `getAvailableZoneIds()`뿐이다.

### 2. 새 API도 기본 시간대는 옛 클래스에서 읽는다

`ZoneId.systemDefault()`가 안에서 무엇을 하는지 JDK 21 바이트코드를 열어 봤다 (확인함, `javap -c java.time.ZoneId`).

```
public static java.time.ZoneId systemDefault();
   0: invokestatic  java/util/TimeZone.getDefault    ← 옛 클래스의 기본값을 꺼내서
   3: invokevirtual java/util/TimeZone.toZoneId      ← 새 타입으로 바꿔 돌려준다
```

- 즉 **JVM의 기본 시간대는 `TimeZone` 한 곳에 저장되어 있고**, `java.time`은 거기서 읽어 간다.
- 그래서 `TimeZone.setDefault`로 바꾸면 `LocalDateTime.now()`(안에서 `ZoneId.systemDefault()`를 쓴다)까지 바뀐다. 운영체제 시간대를 UTC로 준 `jshell`에서 확인했다 (확인함).

```
before: UTC        2026-12-13T09:08:07     ← TZ=UTC로 켠 상태
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneId.of("Asia/Seoul")));
after : Asia/Seoul 2026-12-13T18:08:07     ← ZoneId.systemDefault()와 LocalDateTime.now()가 함께 바뀜
```

### 3. 그래서 한 줄에 둘 다 나온다

안쪽부터 읽는다.

```java
TimeZone.setDefault(            // ③ 옛 클래스의 메서드로 JVM 기본 시간대를 바꾼다 (이 메서드는 옛 클래스에만 있다)
    TimeZone.getTimeZone(       // ② 새 타입(ZoneId)을 옛 타입(TimeZone)으로 바꾼다 (setDefault가 TimeZone을 받으니까)
        ZoneId.of("Asia/Seoul") // ① 새 클래스로 만든다. 이름이 틀리면 여기서 바로 예외
    )
);
```

### 4. `TimeZone`만 쓰면 안 되나

```java
TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));   // [설명용] 더 짧지만 고르지 않았다
```

- 동작은 같다. 하지만 오타가 나면 **조용히 `GMT`** 가 된다 (확인함: `TimeZone.getTimeZone("Asia/seoul")` → `GMT`, 본문 9장).
- 서버는 멀쩡히 뜨고, 9시간 어긋난 데이터가 쌓인 뒤에야 알게 된다.
- common.md 4번째 항목이 `ZoneId.of`로 감싼 이유: "`TimeZone.getTimeZone("Asia/Seoul")`처럼 글자를 바로 주면, `"Asia/seoul"` 같은 오타가 나도 오류 없이 GMT가 된다. 그래서 `TimeZone.getTimeZone(ZoneId.of("Asia/Seoul"))`로 써서, 모르는 이름이면 그 자리에서 실패하게 했다."

### 정리

| 단계 | 쓰는 클래스 | 이유 |
|---|---|---|
| 이름 검사하며 만들기 | `ZoneId` (새) | 틀리면 바로 예외를 던져서 서버가 시작하자마자 멈춘다 |
| 기본 시간대 설정 | `TimeZone` (옛) | `setDefault`가 이 클래스에만 있다. `java.time`도 기본값을 여기서 읽는다 |

## 다음에 이어 갈 것

- 질문 시간은 2026-12-13에 끝났다 (질문 1개).
- 질문이 나오지 않아 이해했는지 확인하지 못한 것은 관련 코드가 생기면 다시 짚는다.
  - **`LocalDateTime`에는 시간대가 없다** (본문 3장): 1단계 첫 엔티티 이슈에서 `BaseTimeEntity`의 `createdAt`(`LocalDateTime`)과 `DATETIME(6)` 컬럼이 생기면 그 코드로 다시 본다.
  - **테스트는 `main()`을 거치지 않아 Gradle 설정이 따로 필요하다** (본문 10장): CI 이슈에서 실제 CI(UTC) 로그로 `TimeZoneIntegrationTest`가 통과하는지 확인한다.
  - **`connectionTimeZone`이 `Instant` 변환에 쓰인다** (본문 7장): 직접 확인하지 않았다. `Instant`나 `Timestamp`를 쓰는 코드가 생기면 확인한다.
- payment-service가 시각을 기록하게 되면, 같은 방식(`main()` + Gradle `systemProperty`)으로 맞췄는지 본다 (common.md "다시 볼 때").
