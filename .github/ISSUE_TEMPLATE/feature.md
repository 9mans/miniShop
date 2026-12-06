---
name: 기능 (feature)
about: 새 API나 기능을 만든다
title: "[stage-N] "
labels: feature
---

## 배경

<!-- 왜 하는가. 어떤 실무 문제와 연결되나. -->

**이 이슈로 배우는 것:** <!-- 한 줄. 예: "DTO와 엔티티를 왜 나누는지" -->

## 할 일

- [ ]
- [ ]
- [ ] 테스트 작성 (성공 경우 + 실패 경우)

## 새 의존성

<!-- build.gradle의 plugins나 dependencies에 새 줄이 생기면 적는다. 0번 세션이 이슈를 만들 때 ADR-0007 의존성 표에 "🟨 예정" 줄을 먼저 추가한다. -->

- [ ] 없음
- [ ] 있음: (의존성 이름) / 근거 ADR: / ADR-0007 표에 예정 줄 추가함 (그 문서 PR 본문에 `Refs #이 이슈 번호`를 적으면 이 이슈에 자동으로 연결된다)

## 완료 조건

<!-- "다 됐다"를 판단하는 기준. 누가 봐도 확인할 수 있게. -->

- [ ] `./gradlew test` 통과
- [ ] (예: `POST /api/v1/products`가 201과 생성된 상품을 반환한다)
- [ ] (예: 이름이 비어 있으면 400과 `INVALID_INPUT` 에러 응답을 반환한다)

## 하지 않을 것

<!-- 이번 이슈 범위 밖. PR이 커지지 않게 미리 적는다. -->

-

## 참고

- 코드 컨벤션: [ADR-0001](https://github.com/9mans/miniShop/blob/main/docs/design/adr/0001-code-conventions.md)
- 설계 문서:
