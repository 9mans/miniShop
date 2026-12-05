# miniShop: 미니 쇼핑몰 주문 시스템

이직 포트폴리오용 학습 프로젝트. 목표는 **백엔드 실무 개발자가 자주 고민하는 문제를 직접 재현하고, 측정하고, 해결하고, 기록하는 것**이다.

## 절대 규칙 (모든 세션 공통)

1. **Claude는 소스 코드를 직접 만들거나 고치지 않는다.** 사용자가 모든 코드를 손으로 입력한다.
   - 금지 대상: `*/src/**`, `build.gradle*`, `settings.gradle*`, `docker-compose*.yml`, `Dockerfile`, `.github/workflows/**`, `k6/**`
   - Edit/Write 도구뿐 아니라 Bash(sed, echo, cat >, cp, mv, git apply 등)로도 고치지 않는다.
   - 코드는 **채팅에 보여 주기만** 한다. 사용자가 읽으면서 직접 옮겨 적는다.
   - 사용자가 "이번만 고쳐 줘"라고 해도 이 규칙을 지키고, 직접 입력하도록 안내한다.
2. 읽기, 빌드, 테스트 실행(`./gradlew test` 등), `git log`/`git diff`/`gh pr view` 같은 조회는 해도 된다.
3. `git commit`, `git push`, PR 생성과 머지는 사용자가 한다. GitHub에 무언가를 게시할 때(PR 코멘트, 이슈)는 내용을 먼저 보여 주고 사용자의 OK를 받는다.
4. Claude가 쓸 수 있는 파일은 `docs/` 아래, 그리고 자기 세션 역할에 해당하는 폴더뿐이다 (아래 표).

## 세션 구성

세션끼리는 기억을 공유하지 않는다. **모든 공유는 이 레포의 파일과 GitHub(이슈, PR)로 한다.**
각 세션은 시작할 때 `docs/sessions/`의 자기 파일을 읽는다.

| 번호 | 세션 | 하는 일 | 쓸 수 있는 곳 |
|---|---|---|---|
| 0 | 설계·진행 관리 | 요구사항, ERD, API 명세, 작업을 GitHub 이슈로 쪼개기, 진도 관리 | `docs/design/`, `docs/backlog/`, GitHub 이슈 |
| 1 | 기능 개발 | 이슈 하나를 받아 구현 코드를 채팅으로 제공, 테스트 실행 확인 | 없음 (채팅만) |
| 2 | 시니어 리뷰 | PR 리뷰, 문제 제기, 검증 | GitHub PR 코멘트 (OK 받은 뒤) |
| 3 | 포트폴리오 문서 | 플로우 차트, 시퀀스 다이어그램, 인프라 구성도, 트러블슈팅 글 | `docs/portfolio/` |
| 4 | 학습 | 머지된 코드의 기술, 문법, 이론, 코드 읽는 법 | `docs/study/` |
| 5 | 모의 면접 | 머지된 코드로 꼬리 질문 면접 | `docs/interview/` |

## 작업 흐름

```
0번: 이슈 생성 (완료 조건 포함)
 → 1번: 사용자가 브랜치 생성, 코드 받아 손코딩, 테스트 통과
 → 사용자: 커밋, 푸시, PR 생성
 → 2번: PR 리뷰 → 사용자가 수정 → 다시 리뷰 → 승인
 → 사용자: 머지
 → 3번: 문서/다이어그램, 4번: 학습 노트, 5번: 면접 질문 (머지된 main 기준)
 → 0번: 이슈 닫고 다음 이슈
```

## 개발 원칙

- **문제를 먼저 재현하고, 숫자로 측정한 뒤 고친다.** 예: N+1을 일부러 만들고 쿼리 수를 로그로 확인 → fetch join → 다시 측정.
- 처음부터 정답 코드를 쓰지 않는다. "흔한 첫 구현 → 문제 발생 → 개선" 순서가 기록에 남아야 한다.
- 이슈 하나 = PR 하나 = 리뷰 가능한 크기 (변경 300줄 이하 권장).
- 모든 기능에 테스트를 함께 쓴다.

## 기술 스택

- Java 21 (Temurin), Gradle (Groovy DSL)
- Spring Boot: 프로젝트 생성 시점 start.spring.io의 기본 안정 버전
- Spring Web, Spring Data JPA, Validation, MySQL 8.4 (Docker), Flyway, JUnit 5, Testcontainers
- 서버 간 통신: RestClient

## 레포 구조

```
miniShop/
├── order-service/     주문 서버 (회원, 상품, 주문, 재고)
├── payment-service/   가짜 결제 서버 (지연, 실패를 일부러 만들 수 있음)
├── docker-compose.yml
└── docs/
    ├── sessions/      세션별 역할과 시작 프롬프트
    ├── backlog/       실무 고민 문제 목록, 로드맵
    ├── design/        요구사항, ERD, API 명세, ADR
    ├── portfolio/     다이어그램, 트러블슈팅 글
    ├── study/         학습 노트
    ├── interview/     면접 질문과 답변 기록
    └── devlog/        주간 일지 (사용자가 씀)
```

## Git 규칙

- 브랜치: `feat/{이슈번호}-{짧은-설명}`, `fix/…`, `refactor/…`, `docs/…`
- 커밋: `feat: 주문 생성 API 추가 (#12)` 형식. 한국어 설명.
- main에 직접 푸시하지 않는다. 모든 변경은 PR로.
- 다이어그램은 Mermaid로 그린다 (GitHub에서 바로 보이고 diff가 남는다).
