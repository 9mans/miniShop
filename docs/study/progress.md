# 학습 진도

4번(학습) 세션이 주제 하나를 마칠 때마다 갱신한다. 다음 세션은 이 파일부터 읽고 이어 간다 ([04-study.md](../sessions/04-study.md)).

## 이번 학습의 주제 목록

- 기준: `main`의 PR #1~#14 (2026-12-07 확인). 모두 문서 PR이고, 코드 변경은 `build.gradle`의 `group` 한 줄(PR #5)뿐이다. 머지된 코드는 프로젝트 생성 커밋 `e969ec5`의 뼈대(두 서버의 `*Application.java`, `build.gradle`, `application.yaml`, 기본 테스트)다.
- 아래 4개가 이번 학습의 "모든 주제"다. 2026-12-07 사용자와 함께 정했다.

| 순서 | 주제 | 다룰 것 | 근거 | 상태 | 문서 |
|---|---|---|---|---|---|
| 1 | Gradle 기초 | 컴파일, 클래스패스, Wrapper, settings/build.gradle, Groovy 문법, 플러그인, 의존성 종류, group 변경 이유 | 머지된 코드 | ✅ 완료 (2026-12-07) | [gradle.md](gradle.md), [gradle-qna.md](gradle-qna.md) |
| 2 | 스프링과 스프링 부트 기초 | 먼저 알아야 할 Java(객체, 인터페이스, 어노테이션, static), IoC 컨테이너와 빈, DI와 생성자 주입, 컴포넌트 스캔, 스프링 vs 스프링 부트, `@SpringBootApplication`, 자동 설정과 스타터, `application.yaml`, `@SpringBootTest` | 머지된 코드 + ADR-0001 5장, ADR-0007 2장 | ✅ 완료 (2026-12-07) | [spring-boot-basics.md](spring-boot-basics.md), [spring-boot-basics-qna.md](spring-boot-basics-qna.md) |
| 3 | 1단계 코딩 전 개념 (예습) | 계층 구조(Controller/Service/Repository), DTO와 `record`, 엔티티를 응답으로 내보내지 않는 이유, 공통 에러 응답과 HTTP 상태 코드, REST API 주소와 페이지 나누기, ERD(PK/FK, 주문 시점 가격), Flyway, Bean Validation | 설계 문서: ADR-0001, ADR-0007, api-spec, erd | ✅ 완료 (2026-12-07). 1단계 코드가 머지되면 실제 코드를 덧붙인다 | [stage1-prep.md](stage1-prep.md), [stage1-prep-qna.md](stage1-prep-qna.md) |
| 4 | 아키텍처 (예습) | 모놀리식과 MSA, 트랜잭션, 장애 전파와 타임아웃, 모노레포와 멀티 모듈 | 설계 문서: ADR-0005, ADR-0006 | ✅ 완료 (2026-12-07). 2·5단계 코드가 머지되면 실제 코드를 덧붙인다 | [architecture.md](architecture.md), [architecture-qna.md](architecture-qna.md) |

- **예습 주제(3, 4)**: 해당 코드는 아직 머지되지 않았다. 사용자가 "코딩 전이니까 배우고 시작하면 좋겠다"고 해서 넣었다. 머지된 **설계 문서**를 근거로 설명하고, ADR의 예시 코드는 "아직 머지되지 않은 예정 코드"라고 표시한다. 1단계 코드가 머지되면 실제 코드 경로와 줄 번호를 덧붙인다.

### 관련 코드가 머지되면 다룰 후보

| 후보 | 다룰 것 | 근거 | 언제 |
|---|---|---|---|
| 개발 자동화 | CI(GitHub Actions), JaCoCo, Dependabot, springdoc | ADR-0003, ADR-0004 | 1단계 자동화 이슈가 머지된 뒤 |
| 프록시와 AOP | `@Transactional`이 동작하는 원리 | ADR-0001 5장 | `@Transactional`을 쓴 서비스 코드가 머지된 뒤 |
| JPA 원리 | 엔티티, 영속성 컨텍스트, 변경 감지, 지연 로딩 | ADR-0007 4장 | 1~2단계 엔티티 코드가 머지된 뒤 |

## 배운 주제

- **Gradle 기초** (A): `.java` → `.class` 컴파일, 클래스패스, 빌드 태스크(`compileJava`, `test`, `bootJar`, `build`), Gradle Wrapper, `settings.gradle`과 `build.gradle`의 역할, Groovy 문법 3가지(대입, 괄호 생략 호출, `{ }` 블록), BOM으로 버전 생략, `implementation`/`compileOnly`/`runtimeOnly`/`annotationProcessor`
- **스프링과 스프링 부트 기초** (2번): 객체와 생성자, `final`, 인터페이스와 다형성, 어노테이션, `static`/`main`, IoC 컨테이너와 빈(기본 싱글톤), DI와 생성자 주입(ADR-0001 5장의 이유 3가지), 컴포넌트 스캔(시작 클래스 패키지 아래), `@Configuration`/`@Bean`, 스프링 vs 스프링 부트, `@SpringBootApplication` = 3개 합친 것, 자동 설정의 조건(`@ConditionalOnClass`, `@ConditionalOnMissingBean`), 스타터, `application.yaml`, `@SpringBootTest`와 Testcontainers `@ServiceConnection`
  - 우리 코드로 확인한 사실: order-service는 JPA 스타터 때문에 DB 주소 없이는 `bootRun`이 실패하고, payment-service는 설정 없이 8080에서 뜬다.
- **1단계 예습** (3번): HTTP 요청·응답, 메서드, 상태 코드(4xx/5xx 구분, 500 남발), `Content-Type`/`Accept`, REST 주소 규칙, 요청 처리 흐름(톰캣 → DispatcherServlet → Controller → Service → Repository), 계층 책임과 호출 방향, 도메인별 패키지, `record` DTO와 엔티티 비노출, 엔티티 규칙(Setter 금지, protected 기본 생성자, `@Builder`), `JpaRepository`와 제네릭, `Optional`과 람다, Bean Validation과 `@Valid`, Java 예외와 enum, `@RestControllerAdvice` 공통 에러 응답, `ResponseEntity`, `PageResponse<T>`와 오프셋 페이징, PK/FK/UK와 ERD, 주문 시점 가격 스냅샷, Flyway와 `ddl-auto: validate`, 단위/슬라이스/통합 테스트
- **아키텍처 예습** (4번): 실행(ADR-0005)과 보관·빌드(ADR-0006) 두 축, 모놀리식과 MSA(서비스별 DB가 기준), 분산 트랜잭션과 Saga, 트랜잭션과 "같은 DB" 조건, 주문·재고는 묶고 결제는 뗀 이유, 네트워크 호출의 세 결과(성공/실패/모름), 스레드와 장애 전파, 연결·읽기 타임아웃, 서킷 브레이커, 트랜잭션 안 외부 호출과 커넥션 고갈, 상태 머신·보상·멱등성 키, 모놀리식의 한계, 도메인 참조 방향, 모노레포·서버별 빌드·공통 모듈 없음의 트레이드오프
- 레포 구성(모노레포/폴리레포)과 아키텍처(모놀리식/MSA)는 서로 다른 축이다. miniShop은 모노레포 + 모놀리식 주문 서버 + 외부 결제 서버를 흉내 낸 서버다.

## 헷갈렸던 개념

다음 주제에서 다시 나오면 짚어 준다.

- **ADR-0005와 ADR-0006을 섞음.** `common` 모듈을 안 만든 이유(ADR-0006)를 "주문과 재고를 트랜잭션으로 묶기 위해서"(ADR-0005)라고 답했다. → "실행(아키텍처) vs 보관·빌드(레포)" 두 축으로 구분. 4번 아키텍처 주제에서 다시 다룬다.
- **답에서 "결과"나 "몇 군데" 같은 마지막 부분을 빠뜨리는 경향.** 결과물 폴더(`build/`), 고칠 곳의 개수(두 군데), 실제로 나는 에러 메시지 등. 과정은 잘 이해한다.
- **`gradle-wrapper.jar`를 Git에 올리는 이유.** 기준은 "다시 만들 수 있느냐".
- **Gradle 본체가 프로젝트 안에 있다고 생각함.** 프로젝트 안에는 Wrapper 파일만 있고, 본체는 `~/.gradle/wrapper/dists/`에 있다.
- 아직 확인하지 못한 것: Groovy 문법(괄호 생략 호출과 `{ }` 블록)을 직접 읽을 수 있는지.
- 아직 확인하지 못한 것: 스프링 기초(2번), 1단계 예습(3번), 아키텍처 예습(4번)은 질문이 없어서 어디까지 이해했는지 모른다. 특히 ADR-0005/0006 구분은 다시 확인하지 못했다. 1단계 코드가 머지되어 그 코드로 다시 볼 때, IoC·DI·컴포넌트 스캔과 계층 구조·DTO·예외 처리를 실제 코드로 짧게 되짚는다.

## 학습 상태

- **2026-12-07: 이번 학습(PR #14 기준 주제 4개)이 모두 끝났다.**
- 다음 학습 세션은 새 주제 목록부터 시작한다. 그때 할 일:
  1. PR #15 이후 머지된 PR과 코드를 확인해서 새 주제 목록을 만든다.
  2. 위 "관련 코드가 머지되면 다룰 후보"(개발 자동화, 프록시와 AOP, JPA 원리) 중 코드가 들어온 것을 목록에 넣는다.
  3. 예습 문서([stage1-prep.md](stage1-prep.md), [architecture.md](architecture.md))와 관련된 코드가 머지됐으면, 그 문서에 실제 코드 경로·줄 번호·PR 번호를 덧붙이고 [설명용] 코드와 다른 점을 고친다.
  4. "헷갈렸던 개념"과 "아직 확인하지 못한 것"을 실제 코드로 짧게 되짚는다.

## 진행 방식 메모

- 2026-12-07부터 "주제 문서 한 번에 → 질문 시간 → Q&A 문서 → 다음 주제 여부 묻기" 방식이다 ([04-study.md](../sessions/04-study.md)). 사용자가 직접 정했다.
