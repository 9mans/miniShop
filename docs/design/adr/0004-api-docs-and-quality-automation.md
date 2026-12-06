# ADR-0004: API 문서는 springdoc, 품질은 CI + JaCoCo + Dependabot으로 1단계부터 자동화한다

- 상태: 승인됨 (2026-12-06)
- 날짜: 2026-12-06
- 적용 범위: order-service, payment-service, `.github/`
- 관련: [로드맵 1단계](../../backlog/practical-problems.md), [API 명세](../api-spec.md), [ADR-0003 AI PR 리뷰](0003-ai-pr-review.md)

## 맥락

- 원래 로드맵에서는 CI(PR마다 자동 빌드·테스트)를 6단계(운영 준비)에 두었다. 그런데
  - AI 리뷰(ADR-0003)와 커버리지 표시는 "PR마다 테스트가 돈다"는 전제가 있어야 의미가 있다.
  - 2번 리뷰 세션은 "테스트는 CI 결과로 확인한다"고 되어 있는데, CI가 없으면 매번 사용자에게 테스트 결과를 물어봐야 한다.
  - 기능 코드가 쌓이기 전에 붙여야 설정이 단순하다. 나중에 붙이면 그때까지 깨진 테스트부터 고쳐야 한다.
- API 문서는 [API 명세](../api-spec.md)에서 "설계는 `api-spec.md`, 구현 결과는 Swagger"로 역할을 나눴다. 어떤 도구로 Swagger 문서를 만들지 정해야 한다.
- 라이브러리는 시간이 지나면 보안 취약점이 발견된다. 손으로 버전을 챙기면 잊는다.

## 결정

### 1. API 문서: springdoc-openapi

- `springdoc-openapi-starter-webmvc-ui` **3.x**를 쓴다. 3.x가 Spring Boot 4 기준이다 (3.2.1이 Boot 4.2.0으로 빌드됨, 2026-12-06 Maven Central 확인). 인터넷 예제에 많은 2.x는 Boot 3용이라 쓰지 않는다.
- 서버를 띄우면 `/swagger-ui/index.html`에서 문서를 보고 API를 호출할 수 있다.
- **운영 환경에서는 문서 화면과 JSON을 끈다.** 켜 두면 API 구조가 외부에 다 보인다. 로컬, 개발 환경에서만 켠다.
- 문서용 어노테이션(`@Operation` 등)은 꼭 필요한 곳에만 쓴다. 컨트롤러가 어노테이션으로 덮이면 코드가 읽기 어려워진다.

**springdoc vs Spring REST Docs**

| | springdoc (채택) | Spring REST Docs |
|---|---|---|
| 문서 만드는 법 | 컨트롤러와 DTO 코드를 읽어 자동 생성 | 테스트를 통과한 요청·응답으로 문서 조각을 만들고 합친다 |
| 장점 | 설정이 짧다. 화면에서 바로 API를 호출해 볼 수 있다. 국내에서 가장 흔하다 | 테스트가 통과해야 문서가 생기므로, 문서가 실제 동작과 어긋날 수 없다 |
| 단점 | 어노테이션에 실제와 다른 설명을 써도 막지 못한다. 문서용 어노테이션이 코드에 섞인다 | 문서마다 테스트를 써야 해서 양이 많다. 설정(Asciidoctor 등)이 어렵다 |
| 고른 이유 | 지금 단계에서는 테스트 작성 자체가 연습 대상이라, 문서용 테스트까지 더하면 부담이 크다. 문서와 실제가 어긋나는 문제는 AI 리뷰와 2번 세션이 `api-spec.md`와 비교해서 잡는다 | |

REST Docs는 "테스트로 문서를 보장하는 방식"이라는 개념만 알아 두고, 면접에서 비교를 질문받으면 위 표로 답한다.

### 2. CI: GitHub Actions로 PR마다 빌드·테스트

- `main`을 대상으로 하는 PR이 열리거나 커밋이 추가되면, **두 서버를 각각** 빌드하고 테스트한다.
- Java 21(Temurin), Gradle 캐시를 쓴다. 테스트에 필요한 MySQL은 Testcontainers가 띄운다. GitHub의 기본 러너(Ubuntu)에는 Docker가 들어 있다.
- CI가 안정되면 main 브랜치 보호 규칙에 "CI 통과 필수(Require status checks)"를 켠다. 테스트가 깨진 PR은 머지할 수 없게 된다.

### 3. 커버리지: JaCoCo + PR 코멘트

- Gradle에 내장된 `jacoco` 플러그인으로 테스트 커버리지(테스트가 실행한 코드 비율)를 잰다. 리포트는 XML로 만든다.
- PR 코멘트는 `madrapps/jacoco-report` 액션으로 단다. 전체 커버리지와 **이번 PR에서 바뀐 줄의 커버리지**를 함께 보여 준다.
- **처음에는 최소 기준을 두지 않고 표시만 한다.** 액션의 기본 기준(80%)을 그대로 두면 기능 코드가 거의 없는 1단계에서 의미 없이 실패한다. 기준을 먼저 정하면 숫자를 맞추려고 의미 없는 테스트를 쓰게 되기도 한다. 2단계를 마칠 때 실제 수치를 보고 기준을 정한다.
- 외부 서비스(Codecov, SonarCloud)는 쓰지 않는다. 회원 가입과 토큰 관리 없이 GitHub 안에서 끝낸다.

### 4. Dependabot: 의존성 자동 업데이트

- `.github/dependabot.yml`에 **order-service, payment-service를 각각** 등록한다 (`package-ecosystem: gradle`, `directory: /order-service`, `/payment-service`).
- **주 1회** 확인한다.
- **업데이트를 그룹으로 묶는다.** 서버마다 한 주에 PR 하나로 모아서, 라이브러리 수만큼 PR이 쏟아지는 것을 막는다.
- Spring Boot 플러그인이 대부분의 라이브러리 버전을 관리하므로(BOM, 버전 묶음표), Dependabot은 주로 Spring Boot 플러그인 버전과 직접 적은 버전(springdoc, JaCoCo 등)을 올린다.
- Dependabot PR도 CI를 통과해야 머지한다. Dependabot이 연 PR에서는 워크플로 권한이 제한된다(GitHub 정책). 커버리지 코멘트 단계가 이 때문에 실패하지 않는지 Dependabot 이슈에서 확인한다. AI 리뷰는 봇 PR에서 돌지 않는다(ADR-0003).

## 고려한 대안

| 대안 | 고르지 않은 이유 |
|---|---|
| CI를 원래대로 6단계에 | 위 "맥락"의 이유. 자동화가 늦을수록 붙이기 어렵다 |
| Spring REST Docs | 위 비교표 |
| Codecov / SonarCloud | 외부 가입, 토큰 관리가 필요하다. 지금은 PR 코멘트로 충분하다 |
| Renovate (Dependabot 대신) | 설정이 더 유연하지만 외부 앱을 설치해야 한다. Dependabot은 GitHub 기본 기능이다 |
| Dependabot 그룹 없이 라이브러리마다 PR | 매주 PR이 여러 개 생겨 관리하기 어렵다 |

## 결과

**좋아지는 점**
- PR을 올리면 빌드, 테스트, 커버리지, (라벨을 붙이면) AI 리뷰까지 자동으로 돈다. 기능 개발은 이 흐름 위에서 시작한다.
- "테스트 커버리지가 얼마예요?", "라이브러리 보안 업데이트는 어떻게 해요?"에 숫자와 설정 파일로 답할 수 있다.

**감수하는 점**
- 기능 코드를 쓰기 전에 자동화 이슈 3개(CI, Dependabot, AI 리뷰)를 먼저 해야 한다.
- 워크플로와 설정 파일을 손으로 쓰고 디버깅해야 한다. YAML 들여쓰기 하나로 실패할 수 있다.
- Dependabot 그룹 PR 하나에 여러 라이브러리가 섞여서, 테스트가 깨지면 어느 라이브러리 때문인지 찾아야 한다.

**다시 검토할 때**
- 2단계를 마칠 때: 커버리지 최소 기준을 정한다.
- 워크플로에 쓴 액션 버전도 Dependabot으로 관리할지(`package-ecosystem: github-actions`): CI 이슈를 마친 뒤 정한다.
- 6단계 배포를 만들 때: CI 워크플로를 배포(CD)까지 이어 붙인다.
