# miniShop: 미니 쇼핑몰 주문 시스템

회원이 상품을 골라 주문하면 재고가 줄고, 외부 결제 서버로 결제하는 작은 주문 시스템입니다.

기능을 많이 만드는 것이 목적이 아닙니다. 기능은 일부러 적게 두고, 백엔드 실무에서 자주 부딪히는 문제(N+1, 재고 동시성, 외부 결제 장애 등)를 **직접 재현하고, 숫자로 측정하고, 고치고, 기록하는 것**이 목적입니다.

> 현재 상태 (2026-12-07): 1단계 진행 중. Docker Compose로 MySQL을 띄우고 order-service를 DB에 연결했습니다([PR #18](https://github.com/9mans/miniShop/pull/18)). 회원·상품·주문 기능 코드는 아직 없습니다.

## 서버 구성

| 서버 | 하는 일 | DB |
|---|---|---|
| order-service | 회원, 상품, 재고, 주문 | MySQL 8.4 |
| payment-service | 가짜 결제 서버. 지연과 실패를 일부러 만들 수 있다 | 처음에는 없음 |

MSA(기능마다 서버와 DB를 따로 두는 구조)가 아닙니다. 주문과 재고는 DB 트랜잭션 하나로 묶어야 해서 주문 서버 하나에 두고, 결제만 실제 PG사(결제 대행사) 서버를 흉내 내는 별도 서버로 뗐습니다. 외부 서버를 부를 때 생기는 타임아웃, 장애 전파, 정합성 문제를 직접 재현하기 위해서입니다. 이유와 트레이드오프(얻는 것과 잃는 것)는 [ADR-0005 서버 구성](docs/design/adr/0005-service-split.md)에 있습니다.

시스템 구성도와 시퀀스 다이어그램은 기능이 머지된 뒤 추가합니다.

## 기술 스택

- Java 21, Spring Boot 4.2, Gradle
- Spring Web MVC, Spring Data JPA, Validation, Flyway
- MySQL 8.4 (Docker)
- 테스트: JUnit 5, AssertJ, Testcontainers
- 서버 간 통신: RestClient

각 기술을 고른 이유와 의존성마다의 근거는 [ADR-0007 기술 스택](docs/design/adr/0007-tech-stack.md)에 있습니다.

## 로컬 실행 방법

레포를 처음 받은 사람 기준입니다. 아래 순서대로 하면 MySQL, order-service(8080), payment-service(8081)가 뜹니다. 이렇게 정한 이유(프로필 기본값, `.env` 읽는 방법, 시간대)는 [구현 결정 기록 common.md](docs/design/decisions/common.md)에 있습니다.

**준비물**

- Docker Desktop (켜 둔 상태)
- Java 21
- 비어 있는 포트 3306(MySQL), 8080, 8081. 컴퓨터에 MySQL이 이미 켜져 있으면 3306이 겹쳐서 컨테이너가 뜨지 않습니다.

### 1. `.env` 만들기

레포 맨 위 폴더에서 견본 파일을 복사합니다.

```bash
cp .env.example .env
```

- `.env`는 DB 비밀번호 같은 비밀 값을 담는 파일입니다. `.gitignore`에 있어서 git에 올라가지 않습니다. Docker Compose와 order-service가 이 파일 하나를 함께 읽습니다.
- 빈 값 두 개를 채웁니다: `MYSQL_ROOT_PASSWORD`(MySQL 관리자 비밀번호), `MYSQL_PASSWORD`(서버가 접속할 계정의 비밀번호). `MYSQL_DATABASE`, `MYSQL_USER`는 견본 값 `minishop`을 그대로 써도 됩니다. `MYSQL_USER`에는 `root`를 쓸 수 없습니다.
- **값을 따옴표로 감싸지 말고, 줄 끝에 주석을 붙이지 마세요.** order-service는 이 파일을 properties 형식(`키=값` 한 줄씩)으로 읽어서, 따옴표와 주석까지 값의 일부로 들어갑니다.

### 2. MySQL 띄우기

```bash
docker compose up -d
```

- `docker-compose.yml`에 적힌 MySQL 8.4 컨테이너(프로그램을 따로 담아 실행하는 상자)를 띄웁니다. `-d`는 터미널을 붙잡지 않고 뒤에서 실행한다는 뜻입니다. 처음에는 이미지를 내려받느라 시간이 걸립니다.

```bash
docker compose ps
```

- 컨테이너 상태를 봅니다. 30초~1분 뒤 `STATUS`가 `Up ... (healthy)`이면 접속을 받을 준비가 된 것입니다. `(health: starting)`이면 조금 더 기다렸다가 다시 봅니다.

### 3. order-service 띄우기 (8080)

```bash
cd order-service
./gradlew bootRun
```

- 프로필(환경마다 다른 설정 묶음)을 지정하지 않으면 `local`로 뜹니다. `local` 설정은 한 단계 위 폴더의 `.env`(`../.env`)를 읽어 2번의 MySQL에 접속합니다.
- 로그에 `HikariPool-1 - Start completed.`(DB 연결 성공)와 `Tomcat started on port 8080 (http)`가 나오면 됩니다.
- 서버가 켜져 있는 동안 이 터미널은 계속 사용 중입니다. 다음 단계는 새 터미널 창에서 합니다.
- **IntelliJ로 실행할 때:** 실행 설정(Run Configuration)의 Working directory를 `$MODULE_WORKING_DIR$`로 둡니다. order-service 모듈 폴더를 뜻하는 IntelliJ 변수입니다. 레포 맨 위 폴더로 되어 있으면 `../.env`가 레포 바깥을 가리켜 `.env`를 못 찾고, `Access denied for user '${MYSQL_USER}'` 오류가 납니다. 서버는 시작 단계에서 조용히 넘어가고 DB에 접속할 때 실패하므로, 이 메시지가 보이면 실행 위치부터 확인하세요.

### 4. payment-service 띄우기 (8081)

새 터미널에서, 레포 맨 위 폴더 기준으로 실행합니다.

```bash
cd payment-service
./gradlew bootRun
```

- payment-service는 DB를 쓰지 않아서 `.env`를 읽지 않습니다.
- 로그에 `Tomcat started on port 8081 (http)`가 나오면 됩니다.

### 끄기

- 서버: 각 터미널에서 `Ctrl + C`
- MySQL: 레포 맨 위 폴더에서 `docker compose down`. 컨테이너만 지우고, 데이터는 볼륨(컨테이너를 지워도 남는 저장 공간) `mysql-data`에 남습니다.

## 로드맵

각 문제는 **재현 → 측정 → 해결 → 다시 측정 → 기록** 순서로 진행합니다. 전체 목록과 진행 상태는 [로드맵](docs/backlog/practical-problems.md)에 있습니다.

| 단계 | 주제 | 상태 |
|---|---|---|
| 1 | 기본 API, 프로젝트 뼈대, 개발 자동화 (CI, 커버리지, AI PR 리뷰) | 진행 중 |
| 2 | JPA (N+1, 페이징, 영속성 컨텍스트, 인덱스) | 예정 |
| 3 | 인증과 인가 (Spring Security, JWT) | 예정 |
| 4 | 트랜잭션과 동시성 (재고 동시 차감, 락, 멱등성) | 예정 |
| 5 | 외부 서버 통신 (타임아웃, 보상 처리, 재시도, 서킷 브레이커) | 예정 |
| 6 | 운영 준비 (로그, 지표, 부하 테스트, 캐시, 배포) | 예정 |
| 7 | 확장 (이벤트, 메시지 큐, 분산 락) | 선택 |

## 트러블슈팅

문제를 하나 해결할 때마다 글 하나를 추가합니다. (아직 없음)

## AI와 일하는 방식

AI(Claude)에게 **코드 수정 권한을 주지 않았습니다.** AI는 코드를 채팅으로 보여 주고 설명하며, 코드 입력과 커밋, 머지는 제가 직접 합니다. 역할을 6개 세션(설계, 개발, 리뷰, 문서, 학습, 면접)으로 나눴고, 세션끼리는 기억을 공유하지 않으므로 규칙(`CLAUDE.md`), 설계 문서, GitHub 이슈의 완료 조건, PR로 맥락을 넘깁니다. 금지 규칙은 문장으로 적는 데 그치지 않고 설정 파일로도 막았습니다. 자세한 구조와 규칙을 바꾼 기록은 [AI 컨텍스트 엔지니어링](docs/portfolio/ai-context-engineering.md)에 있습니다.

## 문서

| 문서 | 내용 |
|---|---|
| [요구사항](docs/design/requirements.md) | 기능 목록과 단계 |
| [ERD](docs/design/erd.md) | 테이블 구조 |
| [API 명세](docs/design/api-spec.md) | 1단계 API |
| [ADR 목차](docs/design/adr/README.md) | 큰 기술 결정과 그 이유, 트레이드오프 7개. 번호는 기록한 순서라서 **읽는 순서는 목차를 따릅니다.** 서버 구성(0005), 모노레포(0006: 두 서버를 레포 하나에, 빌드는 서버마다 따로), 기술 스택(0007), 코드 컨벤션(0001), API 문서·품질 자동화(0004), AI PR 리뷰(0003), 인증 도입 시점(0002) |
| [구현 결정 기록](docs/design/decisions/README.md) | 이슈 하나 안에서 방법이 갈린 구현 선택과 그 이유를 도메인별로 쌓는 곳. 기능 코드와 같은 PR에서 씁니다. 첫 기록: [common.md](docs/design/decisions/common.md) (프로필, `.env`, 시간대) |
| [AI 컨텍스트 엔지니어링](docs/portfolio/ai-context-engineering.md) | AI에게 규칙과 맥락을 주는 구조 |
