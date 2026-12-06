---
name: 실무 문제 (problem)
about: 실무에서 흔한 문제를 재현하고, 측정하고, 해결한다
title: "[stage-N] "
labels: problem
---

## 배경

<!-- 어떤 문제인가. 실무에서 왜 자주 고민하나. -->

**이 이슈로 배우는 것:** <!-- 한 줄. 예: "N+1이 왜 생기고 fetch join이 어떻게 막는지" -->

## 재현 → 측정 → 해결 → 다시 측정

### 1. 재현
<!-- 문제를 일부러 만드는 방법. 예: "주문 10건을 조회하는 테스트를 만들고 SQL 로그를 켠다" -->

- [ ]

### 2. 측정 (고치기 전)
<!-- 무엇을 어떤 숫자로 잴지. 예: 실행된 쿼리 수, 남은 재고, p95 응답 시간 -->

- [ ] 측정 지표:
- [ ] 측정 방법:

### 3. 해결
<!-- 비교해 볼 해결 방법들. 고른 이유는 PR과 트러블슈팅 글에 쓴다. -->

- [ ] 후보 1:
- [ ] 후보 2:

### 4. 다시 측정 (고친 뒤)

- [ ] 같은 방법으로 다시 재서 고치기 전과 비교

## 새 의존성

<!-- build.gradle의 plugins나 dependencies에 새 줄이 생기면 적는다. 0번 세션이 이슈를 만들 때 ADR-0007 의존성 표에 "🟨 예정" 줄을 먼저 추가한다. -->

- [ ] 없음
- [ ] 있음: (의존성 이름) / 근거 ADR: / ADR-0007 표에 예정 줄 추가함 (그 문서 PR 본문에 `Refs #이 이슈 번호`를 적으면 이 이슈에 자동으로 연결된다)

## 완료 조건

- [ ] `./gradlew test` 통과
- [ ] 문제를 보여 주는 테스트가 있다 (고치기 전에는 실패하거나 문제가 보이고, 고친 뒤에는 통과)
- [ ] 고치기 전 / 고친 뒤 수치를 PR 본문에 표로 적었다
- [ ] (3번 세션) 트러블슈팅 글 작성: `docs/portfolio/troubleshooting/`

## 하지 않을 것

-

## 참고

- 코드 컨벤션: [ADR-0001](https://github.com/9mans/miniShop/blob/main/docs/design/adr/0001-code-conventions.md)
- 로드맵: [practical-problems.md](https://github.com/9mans/miniShop/blob/main/docs/backlog/practical-problems.md)
