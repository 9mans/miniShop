# Docker Compose와 볼륨·healthcheck: 명령 한 줄로 MySQL 띄우기

- 기준: `main` (PR #18 머지 커밋 `e80e4ff`, 이슈 #17). Docker 29.10.1, Docker Compose v5.8.1, MySQL 8.4.13 (2026-12-07 이 컴퓨터에서 확인)
- 앞 주제: [02-spring-boot-basics.md](02-spring-boot-basics.md) 8장 (order-service는 DB 주소가 없으면 뜨지 않는다)
- 다음 주제와 나눈 것: `.env` 값을 **스프링이** 읽는 방법은 7번 주제, `--default-time-zone`은 8번 주제(시간대)에서 자세히 다룬다. 여기서는 **Docker Compose가** 하는 일만 본다.

### 이 문서가 다루는 실제 코드

| 파일 | 줄 | 언제 들어왔나 |
|---|---|---|
| `docker-compose.yml` | 1~25 (전체) | PR #18 |
| `.env.example` | 1~13 (전체) | PR #18 |
| `order-service/src/test/java/com/minishop/orderservice/TestcontainersConfiguration.java` | 15~20 (`mysql:8.4`, `withCommand`) | PR #18 |

### 이유를 어디서 가져왔나

- [ADR-0007](../design/adr/0007-tech-stack.md) 3장: MySQL 8.4를 고른 이유, "로컬은 Docker, 테스트는 Testcontainers로 **같은 버전**"
- 이슈 #17: 배경("누구나 명령 몇 줄로 같은 MySQL 8.4를 띄운다"), 할 일(볼륨, healthcheck, `utf8mb4`), 하지 않을 것(`spring-boot-docker-compose`, `Dockerfile`)
- [구현 결정 기록 common.md](../design/decisions/common.md): `.env`를 Compose와 스프링이 함께 읽는 것, MySQL 시간대 옵션
- **기록에 없는 것:** 볼륨 방식, healthcheck 명령과 수치, `utf8mb4` 옵션을 적어 둔 이유. 이 문서에서는 이런 곳에 **[기록 없음]** 이라고 표시하고, 동작만 설명한다. 이유를 지어내지 않는다.

이 문서에서 "확인함"은 2026-12-07에 이 컴퓨터에서 실제로 실행해 본 결과다.

## 목차

0. 한눈에 보기
1. Docker란 무엇이고, 왜 MySQL을 Docker로 띄우나
2. 이미지, 컨테이너, 태그
3. Docker Compose: 실행 옵션을 파일로 적어 두기
4. YAML 읽는 법과 파일 전체 구조
5. `image`와 `ports`: 무엇을 띄우고 어디로 연결하나
6. `environment`와 `.env`: 계정과 비밀번호 넣기
7. `command`: MySQL에 옵션 넘기기
8. 볼륨: 컨테이너를 지워도 데이터 남기기
9. healthcheck: 접속 받을 준비가 됐는지 확인하기
10. 자주 쓰는 명령
11. 테스트(Testcontainers)와의 관계
12. 쓰지 않은 것
13. 한 장으로 보는 처음 실행 순서
14. 자주 헷갈리는 점

---

## 0. 한눈에 보기

```mermaid
flowchart LR
    env[".env<br/>(비밀번호 등, git에 안 올림)"] -->|"${MYSQL_...} 자리에 값 넣기"| compose["docker-compose.yml"]
    compose -->|"docker compose up -d"| container["컨테이너 minishop-mysql-1<br/>(MySQL 8.4 실행 중)"]
    container <-->|"/var/lib/mysql"| volume[("볼륨<br/>minishop_mysql-data")]
    app["order-service<br/>(./gradlew bootRun, 내 Mac에서 실행)"] -->|"localhost:3306"| port["Mac의 3306 포트"]
    port -->|"ports: 3306:3306"| container
    hc["healthcheck<br/>10초마다 mysqladmin ping"] -.-> container
```

- `docker-compose.yml`은 "MySQL 8.4 컨테이너를 이런 옵션으로 띄워라"는 **실행 설명서**다.
- 서버(order-service)는 Docker 안이 아니라 **내 Mac에서** `bootRun`으로 실행한다. Docker 안에는 MySQL만 있다.
- 서버는 `localhost:3306`으로 접속하고, Docker가 그 연결을 컨테이너 안 MySQL에 넘겨 준다.

---

## 1. Docker란 무엇이고, 왜 MySQL을 Docker로 띄우나

### Docker가 풀려는 문제: "내 컴퓨터에서는 되는데요"

프로그램은 혼자 돌지 않는다. 늘 **실행 환경**에 기대어 돈다.
- 운영체제(Mac, Windows, 리눅스)와 그 버전
- 함께 깔려 있어야 하는 라이브러리, 프로그램의 버전 (예: Java 21, MySQL 8.4)
- 설정 파일, 환경 변수, 폴더 위치

그래서 같은 프로그램도 컴퓨터마다 다르게 동작한다. 내 Mac에서는 되는데 동료 Windows에서는 안 되고, 개발 서버에서는 되는데 운영 서버에서는 안 된다. 원인은 대부분 코드가 아니라 **환경의 차이**다.

### Docker의 답: 프로그램과 환경을 통째로 상자에 담는다

**Docker**는 프로그램과 그 프로그램이 돌아가는 데 필요한 환경(리눅스 파일들, 라이브러리, 기본 설정)을 **하나의 묶음(이미지)** 으로 만들고, Docker가 깔린 컴퓨터라면 **어디서든 같은 모습으로 실행(컨테이너)** 하게 해 주는 도구다.

이름의 유래는 화물선의 **선적 컨테이너**다.
- 컨테이너가 생기기 전에는 짐마다 모양이 달라서, 배·트럭·기차에 옮겨 실을 때마다 다시 포장해야 했다.
- 규격 상자에 담으면 안에 무엇이 들었든 **같은 방법으로** 싣고 내린다.
- Docker도 같다. 안에 MySQL이 들었든 Redis든 스프링 서버든, **같은 명령**(`docker run`, `docker compose up`)으로 띄우고 끈다.

### 가상 머신과 무엇이 다른가

"격리된 환경"이라는 말은 가상 머신(VM, 컴퓨터 안에 가짜 컴퓨터를 통째로 하나 더 만드는 것. 예: Parallels로 Mac에서 Windows 띄우기)도 한다. 차이는 **운영체제를 통째로 넣느냐**다.

```mermaid
flowchart TB
    subgraph VM["가상 머신 방식"]
        direction TB
        v1["앱 A + 라이브러리<br/>+ 운영체제 전체"]
        v2["앱 B + 라이브러리<br/>+ 운영체제 전체"]
        vh["가상화 프로그램"]
        vhw["실제 컴퓨터"]
        v1 --> vh
        v2 --> vh
        vh --> vhw
    end
    subgraph CT["컨테이너 방식"]
        direction TB
        c1["앱 A + 라이브러리"]
        c2["앱 B + 라이브러리"]
        ce["Docker 엔진"]
        ck["리눅스 커널 (모든 컨테이너가 함께 씀)"]
        chw["실제 컴퓨터"]
        c1 --> ce
        c2 --> ce
        ce --> ck --> chw
    end
```

가상 머신은 칸마다 **운영체제를 하나씩 통째로** 넣는다. 컨테이너는 운영체제의 핵심을 **함께 쓰고** 앱과 라이브러리만 따로 담는다.

| | 가상 머신 | 컨테이너 |
|---|---|---|
| 안에 든 것 | 운영체제 전체 + 앱 | 앱 + 앱에 필요한 파일만. 운영체제의 핵심(커널, 하드웨어를 직접 다루는 운영체제의 중심 부분)은 바깥 것을 **함께 쓴다** |
| 크기 | 운영체제 전체가 들어서 보통 수 GB 이상 | 앱에 필요한 것만 든다. 우리 `mysql:8.4` 이미지는 내려받는 압축 크기 약 241MB, 풀어서 디스크에 차지하는 크기 약 1.1GB (확인함, `docker images mysql`) |
| 켜지는 데 | 분 단위 (운영체제 부팅) | 초 단위 (프로그램 하나 실행) |
| 격리 정도 | 아주 강하다 | 프로그램 수준. 대부분 용도에는 충분하다 |

컨테이너는 "가벼운 가상 머신"이라기보다 **"울타리 안에서 실행된 프로그램"** 에 가깝다. 컨테이너 안의 MySQL도 실제로는 Docker의 리눅스 위에서 도는 평범한 `mysqld` 프로그램 하나다. 다만 울타리 때문에 이렇게 된다.

| 울타리로 나뉘는 것 | 그래서 생기는 일 | 이 문서에서 |
|---|---|---|
| 파일 | 컨테이너 안 파일은 바깥에서 안 보이고, 컨테이너를 지우면 사라진다 | 그래서 **볼륨**이 필요하다 (8장) |
| 네트워크 | 컨테이너 안 3306 포트는 바깥에서 바로 닿지 않는다 | 그래서 **`ports`** 로 문을 낸다 (5장) |
| 프로그램 목록 | 컨테이너 안에서는 자기 프로그램만 보인다 | Mac에 깔린 다른 MySQL과 섞이지 않는다 |

### Docker를 이루는 것 (이 컴퓨터 기준)

```
[ 내가 치는 명령 ]  docker compose up -d
        │  "MySQL 컨테이너 띄워 줘" 라고 부탁
        ▼
[ Docker 엔진(데몬) ]  뒤에서 계속 돌며 이미지 내려받기, 컨테이너 실행·중지, 볼륨 관리를 실제로 하는 프로그램
        │  이미지가 없으면
        ▼
[ Docker Hub ]  이미지를 모아 둔 공개 저장소 (Maven Central의 Docker판)
```

- `docker` 명령(CLI, 글자로 치는 명령 도구)은 직접 일하지 않는다. **Docker 엔진에게 부탁만** 한다. 그래서 Docker 앱을 켜지 않으면 "엔진에 연결할 수 없다"는 오류가 난다 (14장).
- 컨테이너는 **리눅스** 기술이다. Mac은 리눅스가 아니라서, Mac용 **Docker Desktop**은 작은 리눅스 가상 머신을 하나 띄우고 그 안에서 엔진과 컨테이너를 돌린다. 이 컴퓨터도 그렇다 (확인함, `docker info`: 운영체제 `Docker Desktop`, 커널 `7.0.14-linuxkit`, CPU 종류 `aarch64`(Apple 칩용)). 위 표의 "가상 머신 vs 컨테이너"에서 Mac은 **가상 머신 하나 안에 컨테이너 여러 개**가 도는 모양이다.

### 실무에서 Docker를 쓰는 곳

| 쓰는 곳 | 예 | 우리 프로젝트 |
|---|---|---|
| 개발할 때 필요한 프로그램 띄우기 | MySQL, Redis, Kafka를 내 컴퓨터에 설치하지 않고 컨테이너로 | **지금 하는 것** (이 문서) |
| 테스트 | 테스트마다 진짜 DB 컨테이너를 띄웠다가 지우기 | Testcontainers (11장) |
| 서버 배포 | 내 서버를 이미지로 만들어 운영 서버에서 그대로 실행 | 아직 안 함 (12장) |

이 문서는 첫 번째 쓰임만 다룬다.

### 우리 프로젝트에서 Docker 없이 하면

MySQL을 Mac에 직접 설치하는 방법도 있다. 그러면 이런 일이 생긴다.
- 사람마다 설치한 버전이 다를 수 있다 (8.0, 8.4, 9.x …).
- 설정(문자셋, 시간대)을 사람마다 손으로 맞춰야 한다.
- 다 쓰고 지우거나 처음 상태로 되돌리기 번거롭다.

### 우리 프로젝트가 정한 것

- [ADR-0007](../design/adr/0007-tech-stack.md) 3장: DB는 **MySQL 8.4**(오래 지원하는 LTS 버전). "로컬에서는 Docker로 띄우고, 테스트에서는 Testcontainers로 **같은 버전**을 띄운다."
  - ADR-0007은 같은 장에서 H2(메모리 DB)로 개발·테스트하지 않는 이유도 적었다: "운영 DB와 동작이 달라 버그를 놓친다."
- 이슈 #17 배경: "누구나 명령 몇 줄로 같은 MySQL 8.4를 띄우고, order-service가 거기에 붙게 만든다."

즉 Docker를 쓰는 목적은 **"누구 컴퓨터든 똑같은 MySQL"** 이다. 파일 하나(`docker-compose.yml`)에 버전과 옵션이 적혀 있으니, 레포를 받은 사람은 같은 MySQL을 얻는다.

---

## 2. 이미지, 컨테이너, 태그

Java로 비유하면 이렇다.

| Docker | Java 비유 | 뜻 |
|---|---|---|
| 이미지(image) | 클래스 | 프로그램과 그 프로그램이 돌아갈 환경(리눅스 파일, 설정)을 통째로 묶은 **틀**. 읽기 전용이다 |
| 컨테이너(container) | `new`로 만든 객체 | 이미지로 **실제로 실행한 것**. 하나의 이미지로 여러 컨테이너를 띄울 수 있다 |
| 태그(tag) | 버전 이름 | 이미지 이름 뒤 `:` 다음 부분. `mysql:8.4`의 `8.4` |

- 이미지는 Docker Hub(이미지를 모아 둔 공개 저장소)에서 내려받는다. Maven Central에서 `.jar`를 받는 것과 비슷하다 ([01-gradle.md](01-gradle.md)).
- `mysql:8.4` 태그는 **8.4 계열의 최신 패치 버전**을 가리킨다. 지금 받은 이미지 안의 MySQL은 `8.4.13`이다 (확인함: `docker exec minishop-mysql-1 mysqld --version`). 나중에 이미지를 다시 받으면 `8.4.14`처럼 마지막 숫자가 오를 수 있다. 8.4 안에서의 패치라 동작이 크게 바뀌지는 않는다.
- PR #18 전 테스트가 쓰던 `mysql:latest`는 "가장 최신 버전"이라는 뜻이라, 받는 날에 따라 8.4가 아닌 9.x가 될 수 있었다. 그래서 이슈 #17에서 `mysql:8.4`로 고정했다 (11장).

> Mac 참고: 1장에서 본 것처럼 Mac의 컨테이너는 Docker Desktop의 리눅스 가상 머신 안에서 돈다. 그래서 8장에 나오는 볼륨 경로(`/var/lib/docker/volumes/...`)는 Mac의 Finder에서 보이지 않는다.

---

## 3. Docker Compose: 실행 옵션을 파일로 적어 두기

### Compose 없이 띄우면

같은 MySQL을 `docker run` 명령 하나로 띄울 수도 있다. **[설명용]** 이런 모양이 된다.

```bash
docker run -d --name mysql -p 3306:3306 -e MYSQL_ROOT_PASSWORD=... -e MYSQL_DATABASE=minishop -e MYSQL_USER=minishop -e MYSQL_PASSWORD=... -v mysql-data:/var/lib/mysql --health-cmd "mysqladmin ping -h 127.0.0.1" mysql:8.4 --character-set-server=utf8mb4 ...
```

- 매번 이 긴 명령을 정확히 쳐야 한다. 옵션 하나를 빠뜨리면 다른 MySQL이 뜬다.
- 명령이 git에 남지 않아서, 다른 사람이 같은 옵션을 알 방법이 없다.

### Compose를 쓰면

Docker Compose는 이 옵션들을 **YAML 파일(`docker-compose.yml`)에 적어 두고**, 짧은 명령으로 실행하는 도구다.

```bash
docker compose up -d
```

- 파일이 git에 있으니 **옵션이 기록되고, 리뷰도 받는다.** 1장의 목적("누구 컴퓨터든 똑같은 MySQL")을 이 파일이 지킨다.
- 컨테이너가 여러 개(예: MySQL + Redis)여도 파일 하나, 명령 하나로 띄운다. 지금은 MySQL 하나뿐이다.

### 프로젝트 이름

Compose는 파일이 있는 **폴더 이름**을 프로젝트 이름으로 쓴다. 폴더가 `miniShop`이라 프로젝트 이름은 소문자 `minishop`이다. 그래서 이름이 이렇게 붙는다 (확인함).

| 파일에 적은 이름 | 실제 이름 | 붙는 규칙 |
|---|---|---|
| 서비스 `mysql` | 컨테이너 `minishop-mysql-1` | `{프로젝트}-{서비스}-{번호}` |
| 볼륨 `mysql-data` | 볼륨 `minishop_mysql-data` | `{프로젝트}_{볼륨}` |

`docker ps`나 `docker volume ls`에서 이 이름을 보고 "우리 프로젝트 것"을 알아본다.

---

## 4. YAML 읽는 법과 파일 전체 구조

### YAML 문법 3가지

`application.yaml`과 같은 YAML 형식이다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 10장).

| 모양 | 뜻 | 예 |
|---|---|---|
| `키: 값` | 이름과 값 한 쌍 | `image: mysql:8.4` |
| 들여쓰기 | 바로 위 줄 **안에** 들어 있다는 뜻 (탭 말고 공백) | `mysql:` 아래 `image:`는 "mysql 서비스의 image" |
| `- 값` | 목록(여러 개)의 한 항목 | `- --character-set-server=utf8mb4` |

`["CMD", "mysqladmin", ...]`처럼 대괄호로 쓴 것도 목록이다. `- 값`을 여러 줄 쓴 것과 같은 뜻을 한 줄로 쓴 것이다.

### 파일 전체 (`docker-compose.yml:1-25`, PR #18)

```yaml
services:                              # 1  띄울 컨테이너 목록
  mysql:                               # 2  서비스 이름 (내가 붙인 이름)
    image: mysql:8.4                   # 3  어떤 이미지로 → 5장
    ports:                             # 4  포트 연결 → 5장
      - "3306:3306"                    # 5
    environment:                       # 6  컨테이너에 넘길 환경 변수 → 6장
      MYSQL_ROOT_PASSWORD: ${MYSQL_ROOT_PASSWORD}   # 7
      MYSQL_DATABASE: ${MYSQL_DATABASE}             # 8
      MYSQL_USER: ${MYSQL_USER}                     # 9
      MYSQL_PASSWORD: ${MYSQL_PASSWORD}             # 10
    command:                           # 11 MySQL에 넘길 옵션 → 7장
      - --character-set-server=utf8mb4              # 12
      - --collation-server=utf8mb4_0900_ai_ci       # 13
      - --default-time-zone=+09:00                  # 14
    volumes:                           # 15 이 컨테이너가 쓰는 볼륨 → 8장
      - mysql-data:/var/lib/mysql      # 16
    healthcheck:                       # 17 준비 상태 확인 → 9장
      test: ["CMD", "mysqladmin", "ping", "-h", "127.0.0.1"]   # 18
      interval: 10s                    # 19
      timeout: 5s                      # 20
      retries: 5                       # 21
      start_period: 30s                # 22
                                       # 23
volumes:                               # 24 볼륨 선언 → 8장
  mysql-data:                          # 25
```

(오른쪽 `# 번호`와 설명은 이 문서에서 붙인 것이다. 실제 파일에는 없다.)

- 맨 위 단계에 `services`와 `volumes` 두 덩어리가 있다.
- `services.mysql` 안의 7개 키(`image`, `ports`, `environment`, `command`, `volumes`, `healthcheck`)가 컨테이너 하나의 설정이다.
- 15줄의 `volumes`(서비스 안)와 24줄의 `volumes`(맨 위)는 이름이 같지만 하는 일이 다르다. 8장에서 본다.

---

## 5. `image`와 `ports`: 무엇을 띄우고 어디로 연결하나

### `image: mysql:8.4` (3줄)

2장의 이미지다. 내 컴퓨터에 없으면 `docker compose up` 때 Docker Hub에서 자동으로 내려받는다. 지금 받아 둔 이미지는 `mysql:8.4` 하나다 (확인함: `docker images mysql`).

### `ports: "3306:3306"` (4~5줄)

먼저 용어 두 개.
- **포트(port)**: 컴퓨터 한 대 안에서 프로그램을 구분하는 번호. 아파트 주소(컴퓨터)의 호수(프로그램)라고 생각하면 된다. MySQL은 보통 3306번, 스프링 부트 서버는 8080번을 쓴다.
- **localhost**: "지금 이 컴퓨터 자신"을 가리키는 이름.

컨테이너는 격리되어 있어서, 컨테이너 안 MySQL이 3306번에서 기다려도 **Mac에서는 바로 닿지 않는다.** `ports`가 그 사이에 문을 내 준다.

```
"3306:3306"
  │     └─ 컨테이너 안의 포트 (MySQL이 기다리는 곳)
  └─────── Mac(호스트, 컨테이너를 실행하는 쪽 컴퓨터)의 포트
```

- 그래서 order-service가 `localhost:3306`으로 접속하면 컨테이너 안 MySQL에 닿는다 (`application-local.yaml:5`의 `jdbc:mysql://localhost:3306/...`, 7번 주제).
- 실제로 연결된 모습 (확인함, `docker compose ps`의 PORTS 칸): `0.0.0.0:3306->3306/tcp`. `0.0.0.0`은 "이 Mac의 모든 네트워크 주소"라는 뜻이다.
- Mac에 MySQL을 따로 설치해서 이미 3306을 쓰고 있으면, 같은 번호를 두 프로그램이 쓸 수 없어서 컨테이너가 뜨지 못한다. 그때는 Mac 쪽 MySQL을 끄거나, 왼쪽 숫자를 바꾼다(예: `"3307:3306"`. 그러면 서버 접속 주소도 3307로 바꿔야 한다).

---

## 6. `environment`와 `.env`: 계정과 비밀번호 넣기

### 환경 변수란

**환경 변수**는 프로그램을 실행할 때 바깥에서 넘겨주는 `이름=값` 쌍이다. 프로그램 코드를 고치지 않고 설정을 바꿀 때 쓴다.

MySQL 공식 이미지는 시작할 때 아래 4개 환경 변수를 읽어서 DB와 계정을 만든다.

| 환경 변수 | 하는 일 |
|---|---|
| `MYSQL_ROOT_PASSWORD` | 관리자 계정(root) 비밀번호. 반드시 있어야 한다 |
| `MYSQL_DATABASE` | 처음에 만들 데이터베이스 이름 |
| `MYSQL_USER`, `MYSQL_PASSWORD` | 새로 만들 일반 계정과 비밀번호. 이 계정은 위 데이터베이스에 대한 모든 권한을 받는다 |

`.env.example`의 주석대로, 서버는 root가 아니라 `MYSQL_USER` 계정으로 접속한다.

### `${MYSQL_ROOT_PASSWORD}`: 값은 `.env`에서

7~10줄의 `${이름}`은 "이 자리에 그 이름의 값을 넣어라"는 **자리 표시자**다. 값은 어디서 오나?

- [common.md](../design/decisions/common.md) 2번째 항목: "Docker Compose는 **같은 폴더의 `.env`를 자동으로** 읽지만, 스프링은 `.env`를 저절로 읽지 않는다."
- 그래서 레포 맨 위에 `.env`를 두면 Compose가 읽어서 `${...}` 자리를 채운다.
- `.env`는 `.gitignore`에 있어서 git에 올라가지 않는다. 대신 키 이름과 설명만 담은 `.env.example`을 커밋했다 (이슈 #17 할 일: "DB 비밀번호는 git에 올라가는 파일에 적지 않는다").
- common.md는 이 `.env` **하나를** Compose와 스프링이 **함께** 읽게 정했다. 같은 키(`MYSQL_DATABASE`, `MYSQL_USER`)를 쓰니 "Compose가 만든 DB와 서버가 찾는 DB가 어긋나지 않는다." 스프링 쪽 방법은 7번 주제에서 다룬다.

### 꼭 알아야 할 함정: 이 값은 **처음 한 번만** 쓰인다

MySQL 이미지의 시작 스크립트(`docker-entrypoint.sh`, 컨테이너가 켜질 때 가장 먼저 실행되는 스크립트)를 직접 열어 보면 이렇게 되어 있다 (확인함, 컨테이너 안 `/usr/local/bin/docker-entrypoint.sh`).

```bash
if [ -d "$DATADIR/mysql" ]; then          # 237줄: 데이터 폴더에 mysql 폴더가 이미 있으면
    DATABASE_ALREADY_EXISTS='true'        # 238줄: "이미 DB가 있다"고 표시
fi
...
if [ -z "$DATABASE_ALREADY_EXISTS" ]; then   # 384줄: DB가 없을 때만
    ...                                      #        DB와 계정을 만든다 (초기화)
```

- 데이터 폴더(`/var/lib/mysql`)는 **볼륨**에 있다 (8장). 볼륨에 데이터가 남아 있으면 두 번째 실행부터는 초기화를 **건너뛴다.**
- 그래서 처음 띄운 뒤에 `.env`의 비밀번호를 바꾸고 `docker compose up -d`를 다시 해도 **MySQL 안의 비밀번호는 바뀌지 않는다.** 서버는 새 비밀번호로 접속하려 하니 `Access denied`가 난다.
- 바꾸려면 MySQL 안에서 비밀번호를 바꾸는 SQL을 실행하거나, 볼륨을 지우고(`docker compose down -v`, 10장. 데이터가 모두 사라진다) 처음부터 다시 띄운다.

### `.env`가 없으면

- Compose는 값을 못 찾은 `${...}`를 빈 문자열로 채우고 경고를 낸다.
- MySQL 이미지는 처음 초기화할 때 root 비밀번호가 없으면 시작을 거부한다. 시작 스크립트 141줄에 그 안내 문구(`Database is uninitialized and password option is not specified`)가 있다 (확인함).

---

## 7. `command`: MySQL에 옵션 넘기기

### 동작 원리

`command`에 적은 목록은 컨테이너가 켜질 때 시작 스크립트에 넘어간다. 시작 스크립트는 이렇게 처리한다 (확인함, 시작 스크립트 364~365줄).

```bash
# if command starts with an option, prepend mysqld
if [ "${1:0:1}" = '-' ]; then
    set -- mysqld "$@"
fi
```

- 뜻: 첫 번째 값이 `-`로 시작하면 앞에 `mysqld`(MySQL 서버 프로그램)를 붙인다.
- 그래서 실제로는 `mysqld --character-set-server=utf8mb4 --collation-server=... --default-time-zone=+09:00`이 실행된다. "MySQL 서버를 이 옵션으로 켜라"는 뜻이다.
- 컨테이너에 실제로 들어간 값 (확인함, `docker inspect`): `["--character-set-server=utf8mb4","--collation-server=utf8mb4_0900_ai_ci","--default-time-zone=+09:00"]`

### 옵션 3개

| 옵션 | 뜻 | 근거 |
|---|---|---|
| `--character-set-server=utf8mb4` | 문자셋(글자를 바이트로 저장하는 방식). `utf8mb4`는 한글과 이모지까지 저장할 수 있다 | 이슈 #17 할 일: "문자셋 `utf8mb4` (한글, 이모지까지 저장되는 문자 방식)" |
| `--collation-server=utf8mb4_0900_ai_ci` | 정렬 규칙(collation, 글자를 비교하고 정렬하는 규칙). `ci`는 대소문자를 구분하지 않는다(case insensitive), `ai`는 악센트(é와 e)를 구분하지 않는다(accent insensitive) | [ADR-0007](../design/adr/0007-tech-stack.md) 3장 "잃는 것": 기본 정렬 규칙이 대소문자를 구분하지 않아서 `Kim@a.com`과 `kim@a.com`을 같게 본다. 이메일 규칙은 1단계 회원 이슈에서 정한다 |
| `--default-time-zone=+09:00` | MySQL의 기준 시간대를 한국 시각으로 | [common.md](../design/decisions/common.md) 3번째 항목. **8번 주제(시간대)에서 자세히** |

### 알아 둘 사실: 앞의 두 값은 MySQL 8.4의 기본값과 같다

옵션 없이 `mysqld`의 기본값을 출력해 보면 (확인함, `mysqld --no-defaults --verbose --help`):

```
character-set-server    utf8mb4
collation-server        utf8mb4_0900_ai_ci
default-time-zone       (No default value)
```

- 즉 12~13줄은 적지 않아도 같은 값이다. MySQL 8.0부터 기본값이 `utf8mb4`로 바뀌었다. 그 전(5.7까지)은 기본값이 `latin1`이라 한글이 깨졌기 때문에, 옛 자료에는 이 옵션을 꼭 적으라는 말이 많다.
- **[기록 없음]** 기본값과 같은데도 적어 둔 이유는 이슈와 결정 기록에 없다. 효과만 말하면, 파일만 읽어도 문자셋이 무엇인지 바로 보이고, 테스트용 MySQL(11장)에도 같은 값을 적어서 두 곳이 같다는 것을 눈으로 확인할 수 있다.
- 반면 `default-time-zone`은 기본값이 없다. 따로 정하지 않으면 컨테이너의 시간대(보통 UTC)를 따른다. 그래서 이 옵션은 결과를 실제로 바꾼다 (8번 주제).

---

## 8. 볼륨: 컨테이너를 지워도 데이터 남기기

### 볼륨이 왜 필요한가

컨테이너 안에서 만든 파일은 **컨테이너와 운명을 같이한다.** 컨테이너를 지우면(`docker compose down`) 그 안의 파일도 사라진다.

MySQL은 테이블과 데이터를 `/var/lib/mysql` 폴더에 파일로 저장한다. 볼륨이 없으면:
- `docker compose down` → 다시 `up`할 때마다 **빈 DB**에서 시작한다.
- 넣어 둔 테스트 데이터가 매번 사라진다.

**볼륨(volume)** 은 컨테이너 **바깥에** 따로 둔 저장 공간이다. 컨테이너를 지워도 남는다. 이슈 #17 할 일: "데이터는 볼륨(컨테이너를 지워도 데이터가 남는 저장 공간)에 저장".

### 우리 파일에서

```yaml
services:
  mysql:
    volumes:
      - mysql-data:/var/lib/mysql    # 16줄: 볼륨 mysql-data를 컨테이너의 /var/lib/mysql에 연결
volumes:
  mysql-data:                        # 24~25줄: mysql-data라는 볼륨이 있다고 선언
```

- 16줄 `왼쪽:오른쪽` = `볼륨 이름:컨테이너 안 경로`. 5장의 `ports`와 같은 "바깥:안" 순서다.
- 24~25줄은 "이 프로젝트에서 `mysql-data`라는 이름의 볼륨을 쓴다"는 **선언**이다. `mysql-data:` 뒤에 아무것도 없는 건 "기본 설정으로 만들어라"는 뜻이다. 서비스 쪽(16줄)에서 이름으로 쓰려면 맨 위(24줄)에 선언이 있어야 한다.
- 실제 연결 (확인함, `docker inspect minishop-mysql-1`의 Mounts): 종류 `volume`, 이름 `minishop_mysql-data`, 컨테이너 안 경로 `/var/lib/mysql`, 실제 저장 위치 `/var/lib/docker/volumes/minishop_mysql-data/_data` (2장 참고처럼 Mac이 아니라 Docker의 리눅스 가상 머신 안 경로다).

### 볼륨을 연결하는 두 가지 방법

| | 이름 있는 볼륨 (우리 방식) | 폴더 연결 (bind mount) |
|---|---|---|
| 적는 모양 | `mysql-data:/var/lib/mysql` | `./data/mysql:/var/lib/mysql` (왼쪽이 `./`나 `/`로 시작하는 경로) |
| 데이터가 있는 곳 | Docker가 관리하는 곳 (Mac에서 직접 안 보임) | 내 Mac의 그 폴더 |
| 레포 폴더 | 깨끗하다 | 레포 안에 DB 파일이 생긴다 (`.gitignore`에 넣어야 함) |
| 파일 권한 | Docker가 맞춰 준다 | Mac과 컨테이너의 사용자가 달라 권한 문제가 생길 수 있다 |
| 데이터를 직접 열어 보기 | 어렵다 | 쉽다 |

- **[기록 없음]** 두 방법 중 이름 있는 볼륨을 고른 이유는 이슈와 결정 기록에 없다. 위 표는 두 방법의 일반적인 차이일 뿐, 우리 프로젝트가 이 이유로 골랐다는 기록은 아니다.

### 볼륨이 남아 있는 동안 일어나는 일

- `docker compose down` → 컨테이너는 지워지고 **볼륨은 남는다.** 다시 `up`하면 같은 데이터로 시작한다.
- `docker compose down -v` → 볼륨까지 지운다. **데이터가 모두 사라지고 되돌릴 수 없다.** 다음 `up`은 6장의 "처음 초기화"를 다시 한다.
- 6장의 함정(비밀번호를 바꿔도 반영 안 됨)은 볼륨이 데이터를 **잘 지키고 있어서** 생기는 일이다.

---

## 9. healthcheck: 접속 받을 준비가 됐는지 확인하기

### 왜 "떠 있다"만으로는 부족한가

컨테이너가 **실행 중(running)** 이라는 것과 MySQL이 **접속을 받을 수 있다**는 것은 다르다.
- 처음 띄울 때 MySQL은 데이터 폴더를 만들고, DB와 계정을 만들고(6장 초기화), 한 번 껐다 다시 켠다. 이 동안 컨테이너는 "실행 중"이지만 서버가 접속하면 실패한다.
- **healthcheck**는 정해진 명령을 주기적으로 실행해서 "지금 정말 쓸 수 있나"를 확인하는 설정이다. 이슈 #17 할 일: "healthcheck(컨테이너가 접속을 받을 준비가 됐는지 주기적으로 확인하는 설정)".

### 상태 3가지

| 상태 | 뜻 |
|---|---|
| `starting` | 아직 확인 중 (시작 직후) |
| `healthy` | 확인 명령이 성공했다 |
| `unhealthy` | 확인 명령이 정해진 횟수만큼 연달아 실패했다 |

`docker compose ps`의 STATUS 칸에 괄호로 나온다. 지금: `Up About an hour (healthy)` (확인함).

### 각 줄의 뜻 (17~22줄)

| 줄 | 값 | 뜻 |
|---|---|---|
| `test` | `["CMD", "mysqladmin", "ping", "-h", "127.0.0.1"]` | 컨테이너 **안에서** 실행할 확인 명령. `CMD`는 "뒤의 목록을 명령으로 그대로 실행하라"는 표시. 명령이 종료 코드 0(성공)으로 끝나면 성공 |
| `interval` | `10s` | 10초마다 확인한다 |
| `timeout` | `5s` | 확인 명령이 5초 안에 안 끝나면 실패로 본다 |
| `retries` | `5` | 연달아 5번 실패하면 `unhealthy` |
| `start_period` | `30s` | 시작 후 30초 동안의 실패는 `retries`에 세지 않는다 (초기화 시간을 봐준다). 이 사이에 성공하면 바로 `healthy` |

- 계산해 보면: 정말 고장 난 MySQL도 `unhealthy`가 되기까지 대략 1분 20초(봐주는 30초 + 10초 간격 × 5번) 정도 걸린다. 잘 뜨는 MySQL은 처음 성공한 순간 바로 `healthy`가 된다.
- **[기록 없음]** 10초·5초·5번·30초라는 수치를 고른 이유는 기록에 없다.

### `mysqladmin ping`은 무엇을 확인하나

`mysqladmin`은 MySQL 이미지에 들어 있는 관리용 명령이고, `ping`은 "서버야, 살아 있니?"라고 묻는 기능이다.

실제 healthcheck 기록을 보면 흥미로운 점이 있다 (확인함, `docker inspect`의 Health.Log 마지막 2개).

```
2026-12-07T10:51:06  종료 코드 0  mysqladmin: connect to server at '127.0.0.1' failed
                                  error: 'Access denied for user 'root'@'127.0.0.1' (using password: NO)'
2026-12-07T10:51:16  종료 코드 0  (위와 같음)
```

- 비밀번호 없이 물어서 `Access denied`(접속 거부) 메시지가 나왔는데도 **종료 코드는 0(성공)** 이다.
- `mysqladmin ping`은 **"MySQL 서버 프로그램이 대답하는가"만** 본다. 로그인이 거부돼도 "거부한다고 대답했다" = 서버는 살아 있다로 친다.
- 그래서 healthcheck에 비밀번호를 넣지 않아도 동작한다. 반대로 말하면, `healthy`는 **"계정과 비밀번호가 맞다"까지 보장하지 않는다** (14장).

### `-h 127.0.0.1`이 바꾸는 것

- `-h`는 접속할 호스트(주소)다. `127.0.0.1`은 localhost의 숫자 주소다.
- `-h`를 안 주거나 `localhost`라고 쓰면 `mysqladmin`은 네트워크 대신 **소켓 파일**(같은 컴퓨터 안 프로그램끼리 파일을 통해 대화하는 통로)로 접속한다. `127.0.0.1`이라고 숫자로 쓰면 **TCP 네트워크**(서버가 실제로 외부 접속을 받는 길)로 접속한다.
- 차이가 생기는 때: 6장의 처음 초기화 중에 시작 스크립트는 **네트워크를 끈 임시 서버**를 띄운다 (확인함, 시작 스크립트 124줄: `--skip-networking`). 이때 소켓으로 물으면 임시 서버가 대답해서 `healthy`가 먼저 나올 수 있다. TCP로 물으면 임시 서버는 대답하지 않으니, **진짜 서버가 네트워크를 열었을 때** 비로소 `healthy`가 된다. order-service는 TCP(`localhost:3306`)로 접속하니 같은 길로 확인하는 셈이다.
- **[기록 없음]** 이 효과를 노려서 `-h 127.0.0.1`을 넣었는지는 기록에 없다. 위는 옵션이 만드는 동작의 차이다.

### 지금 `healthy`를 누가 쓰나

- 지금은 **사람이** 본다. 이슈 #17 완료 조건: "`docker compose up -d` → `docker compose ps`에서 mysql이 `healthy`". `healthy`를 확인하고 `bootRun`을 한다.
- order-service의 `bootRun`은 이 상태를 기다리지 않는다. `starting`일 때 서버를 띄우면 DB 접속에 실패할 수 있다.
- Compose 안에서 다른 컨테이너가 "MySQL이 `healthy`가 된 다음에 시작"하게 만드는 설정(`depends_on`의 `condition: service_healthy`)도 있다. 서버도 컨테이너로 띄울 때 쓰는 기능인데, 서버를 Docker 이미지로 만드는 일은 이슈 #17의 "하지 않을 것"이라 지금은 없다.

---

## 10. 자주 쓰는 명령

모두 레포 맨 위 폴더(`docker-compose.yml`이 있는 곳)에서 실행한다. 다른 폴더에서 치면 Compose가 파일을 못 찾는다.

### 띄우기

```bash
docker compose up -d
```

- `up`: 파일에 적힌 서비스를 만들고 실행한다. 이미 떠 있고 설정이 그대로면 아무것도 하지 않는다. 설정을 바꿨으면 컨테이너를 새로 만든다 (볼륨은 그대로).
- `-d`: detached(분리). 터미널을 붙잡지 않고 뒤에서 실행한다. 빼면 MySQL 로그가 터미널에 계속 흐르고, `Ctrl+C`를 누르면 멈춘다.
- 정상이면 `Container minishop-mysql-1 Started` 같은 줄이 나오고 프롬프트로 돌아온다.

#### `up -d` 한 줄이 뒤에서 하는 6단계 ([질문에서 나옴](05-docker-compose-qna.md))

| 단계 | 하는 일 | 우리 프로젝트에서 |
|---|---|---|
| ① 파일 찾기 | 지금 폴더(없으면 위쪽 폴더)에서 `compose.yaml`, `docker-compose.yml` 등 정해진 이름의 파일을 찾는다 | 레포 맨 위의 `docker-compose.yml` |
| ② `.env` 읽기 | 같은 폴더의 `.env`로 `${...}` 자리를 채운다 (6장) | `${MYSQL_ROOT_PASSWORD}` 등 |
| ③ 프로젝트 이름 | 폴더 이름을 소문자로 (3장) | `minishop` |
| ④ 준비물 만들기 (없을 때만) | 네트워크(이 프로젝트 컨테이너끼리 대화하는 통로)와 볼륨 | `minishop_default` (파일에 안 적어도 자동으로 생긴다, 확인함), `minishop_mysql-data` |
| ⑤ 서비스마다 컨테이너 | 이미지가 없으면 내려받고, 설정(`ports`, `environment`, `command`, `volumes`, `healthcheck`)을 붙여 컨테이너를 만들고 시작한다 | `mysql:8.4` → `minishop-mysql-1` |
| ⑥ 컨테이너 안 프로그램 실행 | 이미지에 정해진 "켜지면 실행할 프로그램"이 돈다 | 시작 스크립트 → (볼륨이 비었으면 DB·계정 만들기, 6장) → `mysqld` + `command` 옵션 (7장) |

- **MySQL을 실행하는 건 Compose가 아니라 이미지 안의 시작 스크립트다.** Compose는 "이 이미지로, 이 설정을 붙여서 컨테이너를 켜라"고 Docker 엔진에 부탁할 뿐이다.

이미 떠 있을 때 다시 치면:

| 상황 | Compose가 하는 일 |
|---|---|
| 같은 설정으로 실행 중 | 아무것도 안 한다 (`Running`) |
| 파일 설정을 바꿨다 | 컨테이너를 지우고 새로 만든다 (`Recreate`). 볼륨은 그대로라 데이터는 남는다 |
| 멈춰 있다 | 다시 켠다 |

#### 실행되는 단위는 "이미지"가 아니라 "서비스"

- `up`은 `services:` 아래 **모든 서비스**를 띄운다. 지금은 `mysql` 하나뿐이다 (확인함, `docker compose config --services`).
- **서비스**는 Compose 파일에서 이름 붙인 실행 단위(2줄의 `mysql:`), **이미지**는 그 서비스가 쓰는 재료, **컨테이너**는 실제로 실행된 것이다. 같은 이미지로 서비스 두 개를 만들 수도 있어서 셋을 구분한다.
- **[설명용]** `services:` 아래에 `redis:`(`image: redis:7`)를 추가하면 `up -d` 한 번에 둘 다 뜬다.
- 하나만 띄우려면 끝에 **서비스 이름**을 붙인다: `docker compose up -d mysql`. 그 서비스가 `depends_on`(먼저 떠 있어야 하는 서비스를 적는 설정)으로 기대는 서비스가 있으면 그것도 함께 뜬다.
- 예외: Compose의 `profiles` 키가 붙은 서비스는 따로 지정해야만 뜬다. 우리 파일은 쓰지 않는다. 스프링 프로필([06-spring-profiles.md](06-spring-profiles.md))과는 이름만 같고 전혀 다른 기능이다.

### 상태 보기

```bash
docker compose ps
```

- 이 프로젝트의 컨테이너 목록과 상태를 보여 준다.
- 정상이면 STATUS에 `Up ... (healthy)`, PORTS에 `0.0.0.0:3306->3306/tcp` (확인함).

### 로그 보기

```bash
docker compose logs -f mysql
```

- `logs`: 컨테이너가 출력한 로그를 보여 준다. `mysql`은 서비스 이름(2줄)이다.
- `-f`: follow. 새 로그가 생기면 계속 이어서 보여 준다. `Ctrl+C`로 빠져나온다(컨테이너는 계속 돈다).
- 처음 띄울 때는 `Temporary server started`(9장의 임시 서버), 마지막에 `ready for connections` 같은 줄이 보인다.

### 컨테이너 안 MySQL에 접속하기

```bash
docker compose exec mysql mysql -u root -p
```

- `exec mysql`: `mysql` 서비스 컨테이너 **안에서** 뒤의 명령을 실행한다.
- 뒤의 `mysql`: MySQL 접속 프로그램(클라이언트). 서비스 이름과 프로그램 이름이 같아서 두 번 나온다.
- `-u root`: root 계정으로. `-p`: 비밀번호를 물어보게 한다. `.env`의 `MYSQL_ROOT_PASSWORD`를 입력한다(화면에 안 보인다).
- 정상이면 `mysql>` 프롬프트가 나온다. `exit`로 나온다.

### 멈추기와 지우기

| 명령 | 컨테이너 | 볼륨(데이터) | 언제 |
|---|---|---|---|
| `docker compose stop` | 멈춤 (남아 있음) | 남음 | 잠깐 끌 때. `docker compose start`로 다시 켠다 |
| `docker compose down` | **지움** | 남음 | 다 쓰고 정리할 때. 다음 `up`에서 같은 데이터로 시작 |
| `docker compose down -v` | 지움 | **지움** | DB를 처음 상태로 되돌릴 때만. **데이터가 모두 사라지고 되돌릴 수 없다** |

- `-v`: volumes. 이 프로젝트가 선언한 볼륨(24~25줄)까지 지운다.

---

## 11. 테스트(Testcontainers)와의 관계

`./gradlew test`의 통합 테스트는 `docker-compose.yml`의 MySQL을 쓰지 **않는다.** Testcontainers(테스트 코드에서 Docker 컨테이너를 띄우고 끝나면 지우는 라이브러리)가 테스트마다 따로 MySQL 컨테이너를 띄운다 ([02-spring-boot-basics.md](02-spring-boot-basics.md) 11장).

PR #18에서 테스트용 MySQL을 Compose와 맞췄다 (`TestcontainersConfiguration.java:15-20`).

```java
return new MySQLContainer(DockerImageName.parse("mysql:8.4"))   // 이미지: Compose와 같은 8.4
        .withCommand(                                           // command: Compose와 같은 옵션
                "--character-set-server=utf8mb4",
                "--collation-server=utf8mb4_0900_ai_ci",
                "--default-time-zone=+09:00"
        );
```

| Compose (`docker-compose.yml`) | Testcontainers (`TestcontainersConfiguration.java`) |
|---|---|
| `image: mysql:8.4` (3줄) | `DockerImageName.parse("mysql:8.4")` (15줄) |
| `command:` 목록 (11~14줄) | `.withCommand(...)` (16~20줄) |
| 볼륨 있음: 데이터가 남는다 | 볼륨 없음: 테스트가 끝나면 컨테이너와 데이터가 사라진다 |
| 계정은 `.env`에서 | 계정은 Testcontainers가 정하고, `@ServiceConnection`이 스프링에 알려 준다 |
| healthcheck로 준비 확인 | Testcontainers가 MySQL에 접속될 때까지 스스로 기다린다 |

- 이미지를 맞춘 이유: 이슈 #17 "로컬, 테스트, 다음 이슈의 CI가 같은 버전을 쓰게 하기 위해서" ([ADR-0007](../design/adr/0007-tech-stack.md) 3장 "줄이는 방법": 테스트도 같은 MySQL 8.4).
- `withCommand`로 옵션을 맞춘 이유: [common.md](../design/decisions/common.md) 3번째 항목 "테스트용 MySQL: Compose와 같은 옵션을 준다. **없으면 테스트에서만 UTC가 된다.**"
- Java 문법 한 줄: `.withCommand(...)`처럼 메서드 호출 뒤에 또 `.메서드()`를 잇는 것을 **메서드 체이닝**이라고 한다. `withCommand`가 설정을 바꾼 **자기 자신(컨테이너 객체)을 돌려주기** 때문에 이어서 쓸 수 있다. 그 결과를 `return`해서 빈으로 등록한다.
- 주의: 두 곳에 같은 값을 **따로** 적었다. 한쪽만 바꾸면 로컬과 테스트의 MySQL이 달라진다.

---

## 12. 쓰지 않은 것

| 쓰지 않은 것 | 무엇인가 | 이유 (이슈 #17 "하지 않을 것") |
|---|---|---|
| `spring-boot-docker-compose` 의존성 | `bootRun`을 하면 스프링 부트가 `docker-compose.yml`을 찾아 Compose를 **같이 띄워 주고**, DB 주소도 자동으로 넣어 주는 기능 | "새 의존성이고, 이번에는 **Docker를 직접 띄워 보는 것이 학습 목표**다." 새 의존성에는 근거 ADR이 필요하다 (CLAUDE.md 개발 원칙) |
| 서버의 `Dockerfile` | order-service도 이미지로 만들어 Compose 안에서 띄우는 것 | 이번 이슈 범위 밖. 그래서 서버는 Mac에서 `bootRun`으로 실행하고, 9장의 `depends_on` 조건도 쓰지 않는다 |

---

## 13. 한 장으로 보는 처음 실행 순서

레포를 처음 받은 사람 기준 (이슈 #17 완료 조건, [common.md](../design/decisions/common.md) 1번째 항목의 "얻는 것").

```mermaid
sequenceDiagram
    participant 나
    participant Compose as Docker Compose
    participant C as 컨테이너 (MySQL)
    participant V as 볼륨
    participant S as order-service

    나->>나: .env.example을 복사해 .env를 만들고 비밀번호 채우기
    나->>Compose: docker compose up -d
    Compose->>Compose: .env를 읽어 ${...} 채우기
    Compose->>V: 볼륨 minishop_mysql-data 만들기 (없을 때만)
    Compose->>C: mysql:8.4 + command 옵션으로 실행
    C->>V: 데이터 폴더가 비었나? → 비었으면 DB·계정 만들기 (처음 한 번)
    loop 10초마다
        Compose->>C: mysqladmin ping -h 127.0.0.1
    end
    나->>Compose: docker compose ps → (healthy) 확인
    나->>S: ./gradlew bootRun (order-service 폴더에서)
    S->>C: localhost:3306으로 접속 (계정은 .env, 7번 주제)
```

---

## 14. 자주 헷갈리는 점

- **`.env`의 비밀번호를 바꿨는데 `Access denied`가 난다.** → 6장. 계정은 볼륨이 비어 있을 때 **처음 한 번만** 만들어진다. MySQL 안에서 비밀번호를 바꾸거나, 데이터를 버려도 되면 `docker compose down -v` 후 다시 `up`.
- **`healthy`인데 서버가 DB에 접속을 못 한다.** → 9장. `mysqladmin ping`은 로그인이 거부돼도 성공으로 친다. `healthy`는 "MySQL이 대답한다"까지만 보장한다. 계정·비밀번호·DB 이름은 따로 확인한다. ([common.md](../design/decisions/common.md) 2번째 항목에는 실제로 `.env`를 못 읽어 `Access denied for user '${MYSQL_USER}'`가 난 기록이 있다. 7번 주제에서 다룬다.)
- **`down`과 `down -v`.** → 10장. `-v` 하나 차이로 데이터가 사라진다.
- **Docker Desktop을 안 켜고 `docker compose up`을 쳤다.** → Docker 본체(데몬, 뒤에서 컨테이너를 관리하는 프로그램)에 연결할 수 없다는 오류가 난다. Docker 앱을 먼저 켠다.
- **3306 포트가 이미 쓰이고 있다.** → 5장. Mac에 직접 설치한 MySQL이 떠 있는지 확인한다.
- **`docker-compose`(하이픈)와 `docker compose`(띄어쓰기).** → 예전에는 `docker-compose`라는 별도 프로그램이었고, 지금은 Docker에 포함된 `docker compose` 명령이다. 인터넷 예제에 둘 다 나오는데, 우리는 `docker compose`를 쓴다 (이 컴퓨터: Docker Compose v5.8.1).
- **컨테이너 안의 `localhost`와 Mac의 `localhost`는 다르다.** → healthcheck의 `127.0.0.1`(9장)은 컨테이너 **안에서** 실행되니 컨테이너 자신을 가리킨다. order-service의 `localhost`(5장)는 Mac 자신을 가리키고, `ports`가 그걸 컨테이너로 넘겨 준다.
- **[기록 없음] 표시가 붙은 곳.** → 볼륨 방식(8장), healthcheck 수치와 `-h 127.0.0.1`(9장), 기본값과 같은 문자셋 옵션(7장). 고른 이유를 남기려면 1번 세션이 [common.md](../design/decisions/common.md)에 항목을 추가해야 한다.
