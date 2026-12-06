# ADR 목차

ADR(Architecture Decision Record)은 중요한 기술 결정과 그 이유, 트레이드오프(하나를 얻으면 다른 하나를 잃는 관계)를 남기는 문서다.

- **번호는 기록한 순서**다. 중요도나 읽는 순서가 아니다. 한 번 붙인 번호는 바꾸지 않는다 (PR, 커밋, 다른 문서가 번호로 참조하기 때문).
- **읽는 순서는 아래 표**를 따른다. 큰 구조 → 코드 규칙 → 자동화 → 단계별 결정 순서다.
- 새 ADR을 쓰면 이 표에도 한 줄 추가한다. 쓰는 법은 [템플릿](_template.md)을 본다.

## 읽는 순서

| 순서 | 주제 | ADR | 한 줄 요약 | 상태 |
|---|---|---|---|---|
| 1 | 전체 구조 | [0005 서버 구성](0005-service-split.md) | 주문·재고는 서버 하나에, 결제만 별도 서버로. MSA가 아니다 | 승인됨 |
| 2 | 전체 구조 | [0006 모노레포](0006-monorepo.md) | 두 서버를 레포 하나에, Gradle 빌드는 서버마다 따로 | 승인됨 |
| 3 | 전체 구조 | [0007 기술 스택](0007-tech-stack.md) | Java 21, Spring Boot 4, MySQL 8.4, JPA, Flyway, Gradle Groovy, RestClient | 승인됨 |
| 4 | 코드 규칙 | [0001 코드 컨벤션](0001-code-conventions.md) | 패키지, DTO, 응답·에러 형식, 엔티티, 네이밍, 테스트 규칙 | 승인됨 |
| 5 | 개발 자동화 | [0004 API 문서·품질 자동화](0004-api-docs-and-quality-automation.md) | springdoc, PR마다 CI와 커버리지 코멘트, Dependabot | 승인됨 |
| 6 | 개발 자동화 | [0003 AI PR 리뷰](0003-ai-pr-review.md) | `ai-review` 라벨이 붙으면 Claude가 리뷰 코멘트. 코드 수정 권한 없음 | 승인됨 |
| 7 | 단계별 결정 | [0002 인증은 3단계](0002-authentication-in-stage3.md) | 1~2단계는 요청 본문의 `memberId`, 3단계에서 Spring Security | 승인됨 |

## 상태 뜻

- 제안됨: 초안. 사용자가 확인하기 전
- 승인됨: 확정. 내용은 고치지 않는다 (뜻 풀이 추가는 예외)
- ADR-000M으로 대체됨: 결정이 바뀌어 새 ADR이 대신한다
