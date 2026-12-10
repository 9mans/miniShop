# 스프링과 스프링 부트 기초 질문과 답변

- 날짜: 2026-12-07
- 주제 문서: [02-spring-boot-basics.md](02-spring-boot-basics.md)
- 질문 시간에 문서 내용에 대한 질문은 없었다.
- 아래는 이 주제를 **정하는 과정**에서 나온 질문이다. 학습 순서를 어떻게 정했는지 남겨 두려고 적는다.

표시
- 📌 본문 반영: 주제 문서나 progress.md에 넣을 만한 내용

---

## 1. 주제를 정하며 나온 질문

### Q. 스프링과 스프링 부트 이론은 언제 공부하나? 1단계 코딩 개념(C)보다 먼저 알아야 하지 않나?

**맞다. 먼저 해야 한다.** 처음 뽑은 목록(Gradle → C → B → D)에서 빠져 있었다.

- C에서 다룰 계층 구조 코드(예: [ADR-0001](../design/adr/0001-code-conventions.md) 5장의 `@Service`, `@RequiredArgsConstructor`, `private final ProductRepository`)는 아래 질문에 답할 수 있어야 이해된다.
  - `new`로 만들지 않았는데 누가 넣어 주나? → IoC 컨테이너, DI
  - `@Service`를 붙이면 무슨 일이 일어나나? → 컴포넌트 스캔
  - 왜 생성자 주입인가? → ADR-0001 5장의 세 가지 이유
- [04-study.md](../sessions/04-study.md)의 학습 순서도 Java 문법 → 객체지향 → **Spring 원리** → JPA다.
- 그래서 "스프링과 스프링 부트 기초"를 2번 주제로 넣었다.

📌 본문 반영: [progress.md](progress.md) 주제 목록 (반영함)

### Q. B, C, D는 각각 무엇인가?

| 이름 | 주제 | 근거 문서 |
|---|---|---|
| C | 1단계 코딩 전 개념: 계층 구조, DTO와 `record`, 공통 에러 응답, REST API 주소, ERD, Flyway, Bean Validation | ADR-0001, ADR-0007, api-spec, erd |
| B | 아키텍처: 모놀리식과 MSA, 트랜잭션, 장애 전파와 타임아웃, 모노레포와 멀티 모듈 | ADR-0005, ADR-0006 |
| D | 개발 자동화: CI, JaCoCo, Dependabot, springdoc | ADR-0003, ADR-0004 |

이름(A, B, C, D)은 목록을 적은 순서일 뿐이라 진행 순서와 달라서 헷갈렸다. → progress.md에서는 진행 순서대로 1, 2, 3, 4 번호로 바꿨다.

### Q. PR #14까지만 보고 목록을 줘야 하는데, B와 D는 지금 관련 없지 않나?

**맞다. 같은 기준이면 C도 빠진다.** 04-study.md는 "실제 구현 코드를 함께 남기고, 머지 안 된 코드를 정답처럼 설명하지 않는다"가 기준이다.

| 주제 | 머지된 실제 코드 | 판단 |
|---|---|---|
| Gradle | ✅ `build.gradle` 등 | 완료 |
| 스프링 기초 | ✅ `OrderServiceApplication.java`, 스타터, `application.yaml`, 기본 테스트 | 진행 |
| C, B, D | ❌ 설계 문서(ADR)와 예시 코드뿐 | 코드가 머지된 뒤 |

### 결정: 코딩 전이니까 C와 아키텍처(B)는 예습으로 배운다

- 사용자 결정: "코딩 전이니까 C랑 포멀한 아키텍처는 배우고 시작하면 좋겠다."
- 그래서 C와 B를 **예습 주제**(3번, 4번)로 넣었다. 머지된 설계 문서를 근거로 설명하고, ADR의 예시 코드는 "아직 머지되지 않은 예정 코드"라고 표시한다.
- D(개발 자동화), 프록시와 AOP, JPA 원리는 "관련 코드가 머지되면 다룰 후보"로 남겼다.

📌 본문 반영: [progress.md](progress.md) 주제 목록과 후보 표 (반영함)

---

## 2. 질문 시간 뒤 확인한 것

주제 문서를 쓸 때는 서버를 직접 띄워 보지 못해서 13장 결과를 "예상"으로 적었다. 질문 시간이 끝난 뒤 실행해서 확인했고, 본문을 "확인함"으로 고쳤다.

| 확인한 것 | 결과 | 반영한 곳 |
|---|---|---|
| order-service `java -jar` 실행 | `Tomcat initialized with port 8080` 뒤에 `Failed to configure a DataSource: 'url' attribute is not specified ...`, `Reason: Failed to determine a suitable driver class`로 종료 | 8장, 12장, 13장 |
| payment-service 실행 | `Tomcat started on port 8080`, `Started PaymentServiceApplication in 0.442 seconds` | 13장 |
| payment-service에 `GET /` 요청 | HTTP 404 (톰캣은 떠 있지만 처리할 API가 없음) | 13장 |
| 로그에 `spring.application.name`이 찍히나 | 로그 줄마다 `--- [order-service]`, `--- [payment-service]` | 10장 |

- 아직 확인하지 않은 것: 13장의 `./gradlew bootRun --args='--debug'` 보고서 안의 정확한 자동 설정 클래스 이름. 본문에 "실행해서 확인한다"고 적어 두었다.

📌 본문 반영: 모두 반영함

---

## 다른 주제에서 다시 나온 질문 (2026-12-10)

- **"`@Component`는 빈이 아니고 `@Configuration` 안의 `@Bean`만 빈인가?"** → 아니다, 둘 다 빈이다. 6번 주제 질문 시간에 나왔다. 답은 [06-spring-profiles-qna.md](06-spring-profiles-qna.md) Q3에 있다. 이 문서 본문 5장 끝의 "빈 등록 방법" 표와 같은 내용이다.
